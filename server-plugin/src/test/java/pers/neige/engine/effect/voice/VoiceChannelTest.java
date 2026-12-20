package pers.neige.engine.effect.voice;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.VoicePacket;
import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.common.network.VoicePacket.*;

class VoiceChannelTest {
    private static final @NonNull UUID WORLD = UUID.randomUUID();
    private static final long NOW = 5_000_000_000L;

    private static @NonNull VoiceChannel channel(int receivers) throws IOException {
        val config = new MemoryConfiguration();
        config.set("voice.enabled", true);
        config.set("voice.nearby-distance", 8);
        config.set("voice.max-receivers", receivers);
        return VoiceChannel.load(config, null, PlayerAccessTest.COMPILER);
    }

    private static @NonNull VoiceChannel.Position at(int x) {
        return new VoiceChannel.Position(WORLD, x, 0, 0, NOW);
    }

    private static @NonNull byte[] message(byte kind, long sequence) {
        return new VoicePacket(kind, 1, sequence, kind == FRAME ? new byte[FRAME_BYTES] : null).encode();
    }

    private static VoiceChannel.@NonNull Member join(@NonNull VoiceChannel channel, int x) {
        val member = channel.new Member(UUID.randomUUID());
        assertTrue(member.accept(message(JOIN, 1), NOW));
        member.tick(at(x), packet -> assertEquals(ACK, packet.kind()));
        return member;
    }

    @Test
    void disabledByDefaultAndBoundedWhenEnabled() throws IOException {
        assertEquals(ClientCapabilities.VOICE, ClientCapabilities.SUPPORTED & ClientCapabilities.VOICE);
        val config = new MemoryConfiguration();
        assertNull(VoiceChannel.load(config, null, PlayerAccessTest.COMPILER));
        config.set("voice.enabled", false);
        assertNull(VoiceChannel.load(config, null, PlayerAccessTest.COMPILER));
        config.set("voice.enabled", "yes");
        assertThrows(IOException.class, () -> VoiceChannel.load(config, null, PlayerAccessTest.COMPILER));
        config.set("voice.enabled", true);
        config.set("voice.nearby-distance", 129);
        assertThrows(IOException.class, () -> VoiceChannel.load(config, null, PlayerAccessTest.COMPILER));
        assertThrows(IOException.class, () -> channel(0));
        assertThrows(IOException.class, () -> channel(17));
    }

    @Test
    void oneMemberOnlyHearsSourcesThatRemainNearbyInTheSameWorld() throws IOException {
        val channel = channel(8);
        val speaker = join(channel, 0);
        val inside = join(channel, 8);
        val far = join(channel, 9);
        val moved = join(channel, 2);
        val other = join(channel, 3);
        val elsewhere = new VoiceChannel.Position(UUID.randomUUID(), 1, 0, 0, NOW);
        other.tick(elsewhere, packet -> fail());
        val output = new ArrayList<VoicePacket>();
        assertFalse(speaker.accept(message(FRAME, 2), NOW));
        assertTrue(speaker.accept(message(UNMUTE, 3), NOW));
        val frame = message(FRAME, 4);
        frame[frame.length - 1] = 9;
        assertTrue(speaker.accept(frame, NOW));
        speaker.tick(at(0), output::add);
        moved.tick(at(16), output::add);
        far.tick(at(9), output::add);
        other.tick(elsewhere, output::add);
        assertTrue(output.isEmpty());
        inside.tick(at(8), output::add);
        assertEquals(1, output.size());
        assertEquals(FRAME, output.getFirst().kind());
        assertEquals(9, output.getFirst().pcm()[FRAME_BYTES - 1]);
    }

    @Test
    void receiverLimitAppliesAndWithdrawalCancelsQueuedAudio() throws IOException {
        val channel = channel(1);
        val speaker = join(channel, 0);
        val first = join(channel, 2);
        val second = join(channel, 3);
        val packets = new ArrayList<VoicePacket>();
        assertTrue(speaker.accept(message(UNMUTE, 2), NOW));
        assertTrue(speaker.accept(message(FRAME, 3), NOW));
        speaker.tick(at(0), packets::add);
        first.tick(at(2), packets::add);
        second.tick(at(3), packets::add);
        assertEquals(1, packets.size());
        assertTrue(speaker.accept(message(FRAME, 4), NOW));
        speaker.tick(at(0), packets::add);
        speaker.retire();
        assertFalse(speaker.accept(message(JOIN, 1), NOW));
        first.tick(at(2), packets::add);
        second.tick(at(3), packets::add);
        assertEquals(1, packets.size());
    }

    private static @NonNull VoiceChannel groups() throws IOException {
        val settings = new MemoryConfiguration();
        settings.set("voice.enabled", true);
        val groups = new MemoryConfiguration();
        groups.set("staff.permission", "voice.staff");
        groups.set("staff.max-members", 2);
        groups.set("raid.permission", "voice.raid");
        groups.set("unused.enabled", false);
        return VoiceChannel.load(settings, groups, PlayerAccessTest.COMPILER);
    }

    private static @NonNull byte[] request(@NonNull String name, long seq) {
        return new VoicePacket(JOIN_GROUP, seq, seq, null, name).encode();
    }

    @Test
    void namedRoomsAreOptInBoundedAndPermissionFiltered() throws IOException {
        assertEquals(ClientCapabilities.VOICE_GROUPS, ClientCapabilities.SUPPORTED & ClientCapabilities.VOICE_GROUPS);
        val channel = groups();
        val names = channel.visible(rule -> rule.id().equals("raid"));
        assertEquals(java.util.Set.of("raid"), names.values().keySet());
        val old = channel.new Member(UUID.randomUUID());
        assertFalse(old.accept(request("staff", 1), NOW));
        val listener = channel.new Member(UUID.randomUUID(), true);
        val result = new ArrayList<VoicePacket>();
        assertTrue(listener.accept(request("missing", 1), NOW));
        listener.tick(at(0), permission -> true, result::add);
        assertFalse(listener.joined());
        assertEquals(DENIED, result.removeFirst().kind());
        assertTrue(listener.accept(request("staff", 2), NOW));
        listener.tick(at(0), permission -> false, result::add);
        assertFalse(listener.joined());
        assertEquals(DENIED, result.removeFirst().kind());
        for (int i = 0; i < 2; i++) {
            val member = channel.new Member(UUID.randomUUID(), true);
            assertTrue(member.accept(request("staff", 1), NOW));
            member.tick(at(0), permission -> true, result::add);
            assertEquals(ACK, result.removeFirst().kind());
        }
        assertTrue(listener.accept(request("staff", 3), NOW));
        listener.tick(at(0), permission -> true, result::add);
        assertFalse(listener.joined());
        assertEquals(DENIED, result.removeFirst().kind());
    }

    @Test
    void visibilityChangesArePerMemberDoNotGrantAccessAndStopAfterRetirement() throws IOException {
        val channel = groups();
        assertTrue(channel.hasGroups());
        assertFalse(channel(2).hasGroups());
        val active = channel.new Member(UUID.randomUUID(), true);
        val other = channel.new Member(UUID.randomUUID(), true);
        val nearbyOnly = channel.new Member(UUID.randomUUID());
        val lists = new ArrayList<NbtCompound>();
        nearbyOnly.refreshGroups(rule -> fail(), groups -> fail());
        active.refreshGroups(rule -> false, lists::add);
        active.refreshGroups(rule -> false, groups -> fail());
        assertTrue(lists.removeFirst().values().isEmpty());
        active.refreshGroups(rule -> rule.id().equals("raid"), lists::add);
        assertEquals(java.util.Set.of("raid"), lists.removeFirst().values().keySet());
        assertFalse(active.joined());
        other.refreshGroups(rule -> true, lists::add);
        assertEquals(2, lists.removeFirst().values().size());
        assertTrue(active.accept(request("raid", 1), NOW));
        active.tick(at(0), rule -> false, packet -> assertEquals(DENIED, packet.kind()));
        assertFalse(active.joined());
        active.refreshGroups(rule -> false, lists::add);
        assertTrue(lists.removeFirst().values().isEmpty());
        other.refreshGroups(rule -> true, groups -> fail());
        active.refreshGroups(rule -> true, lists::add);
        assertFalse(active.joined());
        assertEquals(2, lists.removeFirst().values().size());
        active.retire();
        active.refreshGroups(rule -> fail(), groups -> fail());
        assertTrue(lists.isEmpty());
    }

    @Test
    void speechNeverCrossesRoomsOrSurvivesRevocationInEitherDirection() throws IOException {
        val channel = groups();
        val result = new ArrayList<VoicePacket>();
        val speaker = channel.new Member(UUID.randomUUID(), true);
        val target = channel.new Member(UUID.randomUUID(), true);
        val different = channel.new Member(UUID.randomUUID(), true);
        val nearby = join(channel, 0);
        val far = new VoiceChannel.Position(UUID.randomUUID(), 4000, 60, 0, NOW);
        for (val member : java.util.List.of(speaker, target, different)) {
            assertTrue(member.accept(request(member == different ? "raid" : "staff", 1), NOW));
            member.tick(member == target ? far : at(0), permission -> true, result::add);
            assertEquals(ACK, result.removeFirst().kind());
        }
        assertTrue(speaker.accept(message(UNMUTE, 2), NOW));
        assertTrue(speaker.accept(message(FRAME, 3), NOW));
        speaker.tick(at(0), permission -> true, result::add);
        different.tick(at(0), permission -> true, result::add);
        nearby.tick(at(0), result::add);
        assertTrue(result.isEmpty());
        target.tick(far, permission -> true, result::add);
        assertEquals(FRAME, result.removeFirst().kind());
        assertTrue(speaker.accept(message(FRAME, 4), NOW));
        speaker.tick(at(0), permission -> true, result::add);
        speaker.tick(at(0), permission -> false, result::add);
        assertEquals(DENIED, result.removeFirst().kind());
        target.tick(far, permission -> true, result::add);
        assertTrue(result.isEmpty());
        assertTrue(speaker.accept(request("staff", 5), NOW));
        speaker.tick(at(0), permission -> true, result::add);
        assertEquals(ACK, result.removeFirst().kind());
        assertFalse(speaker.accept(new VoicePacket(FRAME, 5, 6, new byte[FRAME_BYTES]).encode(), NOW));
        assertTrue(speaker.accept(new VoicePacket(UNMUTE, 5, 7, null).encode(), NOW));
        assertTrue(speaker.accept(new VoicePacket(FRAME, 5, 8, new byte[FRAME_BYTES]).encode(), NOW));
        speaker.tick(at(0), permission -> true, result::add);
        target.tick(far, permission -> false, result::add);
        assertEquals(DENIED, result.removeFirst().kind());
        assertFalse(target.joined());
        assertTrue(result.isEmpty());
    }

    @Test
    void rejectsInvalidOrUnboundedRoomDefinitions() {
        val settings = new MemoryConfiguration();
        settings.set("voice.enabled", true);
        settings.set("voice.max-receivers", 2);
        val groups = new MemoryConfiguration();
        groups.set("staff.permission", "");
        assertThrows(IOException.class, () -> VoiceChannel.load(settings, groups, PlayerAccessTest.COMPILER));
        groups.set("staff.permission", "test.voice");
        groups.set("staff.max-members", 4);
        assertThrows(IOException.class, () -> VoiceChannel.load(settings, groups, PlayerAccessTest.COMPILER));
        groups.set("staff.max-members", 2);
        groups.set("nearby.permission", "test.nearby");
        assertThrows(IOException.class, () -> VoiceChannel.load(settings, groups, PlayerAccessTest.COMPILER));
        groups.set("nearby", null);
        for (int i = 0; i < 32; i++) groups.set("room-" + i + ".permission", "test.voice");
        assertThrows(IOException.class, () -> VoiceChannel.load(settings, groups, PlayerAccessTest.COMPILER));
    }

    @Test
    void rejectsBadSizeDuplicationOldMembershipAndExcessTrafficButAlwaysAllowsLeave() throws IOException {
        val member = join(channel(2), 0);
        assertFalse(member.accept(new byte[]{FRAME}, NOW));
        assertFalse(member.accept(new byte[FRAME_BYTES * 2], NOW));
        assertFalse(member.accept(message(ACK, 3), NOW));
        assertTrue(member.accept(message(UNMUTE, 2), NOW));
        assertFalse(member.accept(message(UNMUTE, 2), NOW));
        assertFalse(member.accept(new VoicePacket(FRAME, 2, 3, new byte[FRAME_BYTES]).encode(), NOW));
        int accepted = 0;
        for (int sequence = 4; sequence < 50; sequence++) {
            if (member.accept(message(FRAME, sequence), NOW)) accepted++;
        }
        assertEquals(22, accepted);
        assertTrue(member.accept(message(LEAVE, 50), NOW));
        assertFalse(member.joined());
        assertFalse(member.accept(message(FRAME, 51), NOW + 1_000_000_000L));
        assertTrue(member.accept(new VoicePacket(JOIN, 52, 52, null).encode(), NOW + 1_000_000_000L));
        assertFalse(member.accept(message(UNMUTE, 53), NOW + 1_000_000_000L));
    }

    @Test
    void simultaneousSpeakersAreMixedWithoutOverflow() throws IOException {
        val channel = channel(3);
        val first = join(channel, 0);
        val other = join(channel, 1);
        val target = join(channel, 2);
        val frame = new byte[FRAME_BYTES];
        frame[1] = 100;
        frame[3] = -100;
        for (val member : java.util.List.of(first, other)) {
            member.accept(message(UNMUTE, 2), NOW);
            member.accept(new VoicePacket(FRAME, 1, 3, frame).encode(), NOW);
            member.tick(at(0), ignored -> {});
        }
        val received = new ArrayList<VoicePacket>();
        target.tick(at(2), received::add);
        assertEquals(1, received.size());
        val mixed = received.getFirst().pcm();
        assertArrayEquals(new byte[] {-1, 127, 0, -128}, java.util.Arrays.copyOf(mixed, 4));
    }

    @Test
    void stalePositionsAndPendingAudioExpire() throws IOException {
        val channel = channel(1);
        val speaker = join(channel, 0);
        val listener = join(channel, 2);
        val later = new VoiceChannel.Position(WORLD, 1, 0, 0, NOW + 500_000_000L);
        speaker.accept(message(UNMUTE, 2), NOW);
        speaker.accept(message(FRAME, 3), NOW);
        speaker.tick(at(0), packet -> fail());
        listener.tick(later, packet -> fail());
        long last = NOW + 900_000_000L;
        speaker.accept(message(FRAME, 4), last);
        val current = new VoiceChannel.Position(WORLD, 0, 0, 0, last);
        speaker.tick(current, packet -> fail());
        listener.tick(current, packet -> fail());
    }
}
