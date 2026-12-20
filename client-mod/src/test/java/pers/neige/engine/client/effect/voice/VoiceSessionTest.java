package pers.neige.engine.client.effect.voice;

import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.LineUnavailableException;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.VoicePacket;
import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.common.network.VoicePacket.*;

class VoiceSessionTest {
    private final @NonNull List<VoicePacket> sent = new ArrayList<>();
    private final VoiceSession.@NonNull Synthetic device = new VoiceSession.Synthetic();
    private final @NonNull VoiceSession voice = new VoiceSession(device, sent::add);

    @Test
    void packetsNeverOpenDevicesOrGrantMicrophoneConsent() {
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 0);
        voice.receive(new VoicePacket(FRAME, 1, 2, device.capture()).encode(), 0);
        assertFalse(voice.open());
        assertFalse(voice.microphone(true));
        assertFalse(voice.capture());
        assertTrue(sent.isEmpty());
        assertTrue(voice.join(0));
        assertFalse(voice.join(0));
        assertFalse(voice.microphone(true));
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        assertTrue(voice.joined());
        voice.receive(new VoicePacket(UNMUTE, 1, 2, null).encode(), 2);
        assertTrue(voice.muted());
        assertFalse(voice.capture());
        assertEquals(1, sent.size());
    }

    @Test
    void syntheticFrameUsesActualWireFormatWithoutPlaybackAndRejectsOldMembership() {
        assertTrue(voice.join(0));
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        assertTrue(voice.microphone(true));
        assertTrue(voice.capture());
        assertTrue(voice.state().get("input-open").getAsBoolean());
        val encoded = sent.getLast().encode();
        assertEquals(FRAME_BYTES, VoicePacket.decode(encoded).pcm().length);
        voice.receive(encoded, 2);
        voice.receive(encoded, 3);
        assertEquals(1, voice.state().get("played").getAsInt());
        assertTrue(voice.microphone(false));
        assertFalse(voice.state().get("input-open").getAsBoolean());
        assertFalse(voice.capture());
        voice.close(true);
        assertTrue(voice.join(4));
        val newId = sent.getLast().membership();
        voice.receive(new VoicePacket(ACK, newId, 7, null).encode(), 5);
        voice.receive(new VoicePacket(FRAME, 1, 8, device.capture()).encode(), 6);
        assertTrue(voice.muted());
        assertEquals(1, voice.state().get("played").getAsInt());
    }

    @Test
    void channelSwitchRequiresNewListeningAndMicrophoneConsent() {
        assertFalse(voice.join(0, "invalid group"));
        assertTrue(voice.join(0, "staff"));
        val request = VoicePacket.decode(sent.getLast().encode());
        assertEquals(JOIN_GROUP, request.kind());
        assertEquals("staff", request.group());
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        assertTrue(voice.microphone(true));
        assertTrue(voice.capture());
        assertFalse(voice.join(2, "raid"));
        voice.close(true);
        assertFalse(voice.open());
        assertTrue(voice.muted());
        assertTrue(voice.join(3, "raid"));
        val next = sent.getLast().membership();
        voice.receive(new VoicePacket(ACK, 1, 2, null).encode(), 4);
        assertFalse(voice.joined());
        voice.receive(new VoicePacket(ACK, next, 3, null).encode(), 5);
        assertTrue(voice.joined());
        assertFalse(voice.capture());
        voice.receive(new VoicePacket(FRAME, 1, 4, device.capture()).encode(), 6);
        assertEquals(0, voice.state().get("played").getAsInt());
        voice.receive(new VoicePacket(DENIED, next, 5, null).encode(), 7);
        assertEquals("voice-denied", voice.error());
        assertFalse(voice.open());
        assertTrue(voice.muted());
        assertFalse(voice.capture());
    }

    @Test
    void removingAChoiceClosesPendingAndActiveMembershipWithoutRestoringConsent() {
        assertTrue(voice.join(0, "raid"));
        voice.revoke();
        assertEquals(LEAVE, sent.getLast().kind());
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        assertFalse(voice.joined());
        assertFalse(voice.open());
        assertTrue(voice.join(2, "raid"));
        val id = sent.getLast().membership();
        voice.receive(new VoicePacket(ACK, id, 2, null).encode(), 3);
        assertTrue(voice.microphone(true));
        assertTrue(voice.capture());
        voice.revoke();
        voice.receive(new VoicePacket(DENIED, id, 3, null).encode(), 4);
        assertFalse(voice.capture());
        assertFalse(voice.open());
        assertTrue(voice.muted());
        assertEquals(2, voice.state().get("closed").getAsInt());
        assertEquals("voice-denied", voice.error());
        assertTrue(voice.join(5, "raid"));
        assertFalse(voice.joined());
        assertTrue(voice.muted());
    }

    @Test
    void newControlMessagesPreserveNearbyFormatAndRejectMalformedIds() {
        val join = new VoicePacket(JOIN, 1, 1, null).encode();
        assertEquals(17, join.length);
        assertEquals("", VoicePacket.decode(join).group());
        assertEquals(1617, new VoicePacket(FRAME, 1, 2, device.capture()).encode().length);
        join[0] = JOIN_GROUP;
        assertNull(VoicePacket.decode(join));
        val group = new VoicePacket(JOIN_GROUP, 1, 1, null, "raid").encode();
        group[17] = (byte) 0xFF;
        assertNull(VoicePacket.decode(group));
        assertNull(VoicePacket.decode(java.util.Arrays.copyOf(group, 50)));
        assertFalse(VoicePacket.validGroup("nearby"));
    }

    @Test
    void timeoutAndDisconnectCloseEveryDeviceExactlyOnce() {
        voice.join(1);
        voice.receive(new VoicePacket(ACK, 1, 1, null).encode(), 2);
        voice.microphone(true);
        voice.capture();
        voice.expire(6_000_000_000L);
        voice.close(false);
        assertFalse(voice.open());
        assertFalse(voice.joined());
        assertFalse(voice.state().get("input-open").getAsBoolean());
        assertEquals(1, voice.state().get("closed").getAsInt());
        assertEquals(LEAVE, sent.getLast().kind());
        voice.join(6_000_000_001L);
        voice.close(false);
        assertEquals(2, voice.state().get("closed").getAsInt());
        assertEquals(JOIN, sent.getLast().kind());
    }

    @Test
    void anUnavailableConnectionCannotPreventClosingLocalDevices() {
        val session = new VoiceSession(device, packet -> {
            if (packet.kind() == LEAVE) throw new IllegalStateException("disconnected");
        });
        session.join(0);
        session.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        session.microphone(true);
        session.capture();
        assertDoesNotThrow(() -> session.close(true));
        assertEquals("voice-disconnected", session.state().get("error").getAsString());
        assertFalse(session.open());
        assertTrue(session.muted());
        assertFalse(session.state().get("input-open").getAsBoolean());
        assertEquals(1, session.state().get("closed").getAsInt());
    }

    @Test
    void failedDevicesNeverRetryAutomatically() {
        val broken = new VoiceSession.Device() {
            boolean unavailable = true;
            int stops;
            @Override public void listen() throws LineUnavailableException {
                if (unavailable) throw new LineUnavailableException();
            }
            @Override public byte[] capture() throws LineUnavailableException { throw new LineUnavailableException(); }
            @Override public boolean play(@NonNull byte[] frame) { throw new IllegalStateException(); }
            @Override public void stopCapture() { stops++; }
            @Override public void close() { stops++; }
        };
        val session = new VoiceSession(broken, sent::add);
        assertFalse(session.join(0));
        assertFalse(session.open());
        assertTrue(sent.isEmpty());
        broken.unavailable = false;
        assertTrue(session.join(0));
        session.receive(new VoicePacket(ACK, 1, 1, null).encode(), 1);
        session.microphone(true);
        assertFalse(session.capture());
        assertTrue(session.muted());
        assertFalse(session.capture());
        session.receive(new VoicePacket(FRAME, 1, 2, device.capture()).encode(), 2);
        assertFalse(session.open());
        assertEquals(3, broken.stops);
    }
}
