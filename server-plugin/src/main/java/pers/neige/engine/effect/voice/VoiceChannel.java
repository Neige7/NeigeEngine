package pers.neige.engine.effect.voice;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.PlayerAccess;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.VoicePacket;
import static pers.neige.engine.common.network.VoicePacket.*;

/** One local set of rooms per catalog. Only the owner samples position and access conditions. */
public final class VoiceChannel {
    public record Position(@NonNull UUID world, double x, double y, double z, long time) {}
    private record Audio(@NonNull Member source, long sourceId, long targetId, long time, @NonNull byte[] pcm) {}
    private static final long FRESH = 200_000_000L;
    @RequiredArgsConstructor
    private static final class Room {
        private final @NonNull String id;
        private final @Nullable PlayerAccess condition;
        private final int limit;
        private final @NonNull Map<UUID, Member> listeners = new ConcurrentHashMap<>();

        synchronized boolean add(@NonNull Member member) {
            if (listeners.size() >= limit && !listeners.containsKey(member.player)) return false;
            listeners.put(member.player, member);
            return true;
        }
    }

    private final @NonNull Room nearby = new Room("nearby", null, Integer.MAX_VALUE);
    private final @NonNull Map<String, Room> groups = new LinkedHashMap<>();
    private final int distanceSquared, maxReceivers;

    private VoiceChannel(int radius, int limit) {
        distanceSquared = radius * radius;
        maxReceivers = limit;
    }

    public static @Nullable VoiceChannel load(@NonNull ConfigurationSection settings, @Nullable ConfigurationSection categories,
                                       @NonNull PlayerAccess.Compiler compiler)
        throws IOException {
        if (!settings.contains("voice")) return null;
        val voice = settings.getConfigurationSection("voice");
        if (voice == null || !voice.isBoolean("enabled")) throw new IOException("voice.enabled 应为布尔值");
        if (!voice.getBoolean("enabled")) return null;
        val channel = new VoiceChannel(option(voice, "nearby-distance", 32, 128), option(voice, "max-receivers", 8, 16));
        if (categories == null) return channel;
        for (val id : categories.getKeys(false)) {
            val node = categories.getConfigurationSection(id);
            if (node == null || node.contains("enabled") && !node.isBoolean("enabled")) {
                throw new IOException("voice-groups/ 中 " + id + " 的 enabled 应为布尔值");
            }
            if (!node.getBoolean("enabled", true)) continue;
            if (!validGroup(id) || channel.groups.size() >= 32) throw new IOException("voice-groups/ 频道 ID 不合法或超过 32 个频道");
            val access = PlayerAccess.load("voiceGroupId", id, node.get("condition"), node.get("permission"), compiler);
            int limit = node.getInt("max-members", channel.maxReceivers + 1);
            if (node.contains("max-members") && !node.isInt("max-members") || limit < 2 || limit > channel.maxReceivers + 1) {
                throw new IOException("voice-groups/ 中 " + id + " 的 max-members 应为 2 至 " + (channel.maxReceivers + 1));
            }
            channel.groups.put(id, new Room(id, access, limit));
        }
        return channel;
    }

    public boolean hasGroups() {
        return !groups.isEmpty();
    }

    public @NonNull NbtCompound visible(@NonNull Predicate<PlayerAccess> allowed) {
        val result = new NbtCompound();
        for (val room : groups.values()) if (room.condition != null && allowed.test(room.condition)) result.putBoolean(room.id, true);
        return result;
    }

    private static int option(@NonNull ConfigurationSection section, @NonNull String key, int fallback, int max) throws IOException {
        int number = section.getInt(key, fallback);
        if ((section.contains(key) && !section.isInt(key)) || number < 1 || number > max) {
            throw new IOException("voice." + key + " 应为 1 至 " + max + " 的整数");
        }
        return number;
    }

    private boolean reachable(@NonNull Room room, @NonNull Position current, @Nullable Position other) {
        if (other == null || current.time - other.time > FRESH) return false;
        if (room != nearby) return true;
        if (!current.world.equals(other.world)) return false;
        double x = current.x - other.x, y = current.y - other.y, z = current.z - other.z;
        return x * x + y * y + z * z <= distanceSquared;
    }

    public final class Member {
        private final @NonNull UUID player;
        private final boolean supportsGroups;
        private @Nullable NbtCompound advertised;
        private final @NonNull ArrayBlockingQueue<Audio> inbox = new ArrayBlockingQueue<>(4);
        private volatile @Nullable Room room;
        private @NonNull String requested = "";
        private volatile @Nullable Position position;
        private volatile long joined;
        private volatile boolean muted = true;
        private volatile boolean retired;
        private long previous, sequence, window, ack;
        private int controls, frames;
        private volatile int received, delivered, rejected;
        // Keep just the latest captured frame. Never schedule work proportional to the input rate.
        private @Nullable byte[] speaking;
        private long captured;

        public Member(@NonNull UUID player) { this(player, false); }

        public Member(@NonNull UUID player, boolean supportsGroups) {
            this.player = player;
            this.supportsGroups = supportsGroups;
        }

        public boolean joined() { return joined != 0; }

        // Player scheduler only, even before joining. Never use this UI snapshot to authorize a frame.
        public void refreshGroups(@NonNull Predicate<PlayerAccess> allowed, @NonNull Consumer<NbtCompound> publish) {
            if (!supportsGroups || retired) return;
            val next = visible(allowed);
            if (retired || next.equals(advertised)) return;
            advertised = next;
            publish.accept(next);
        }

        public synchronized boolean accept(@NonNull byte[] bytes, long now) {
            if (retired) return false;
            if (now - window >= 1_000_000_000L || window == 0) {
                window = now;
                frames = controls = 0;
            }
            if (bytes.length == 0 || (bytes[0] == FRAME && ++frames > 24)
                || (bytes[0] != FRAME && bytes[0] != LEAVE && ++controls > 8)) {
                rejected++;
                return false;
            }
            val packet = VoicePacket.decode(bytes);
            if (packet == null || packet.sequence() <= previous || packet.kind() == ACK || packet.kind() == DENIED
                || (packet.kind() == JOIN_GROUP && !supportsGroups)
                || (packet.kind() == JOIN || packet.kind() == JOIN_GROUP ? packet.membership() != packet.sequence() || joined()
                    : !joined() || packet.membership() != joined)) {
                rejected++;
                return false;
            }
            previous = packet.sequence();
            switch (packet.kind()) {
                case JOIN, JOIN_GROUP -> {
                    joined = previous;
                    ack = 0;
                    requested = packet.group();
                }
                case LEAVE -> leave();
                case MUTE -> { muted = true; speaking = null; }
                case UNMUTE -> muted = false;
                case FRAME -> {
                    if (muted) { rejected++; return false; }
                    speaking = packet.pcm();
                    captured = now;
                    received++;
                }
                default -> { return false; }
            }
            return true;
        }

        private void leave() {
            joined = 0;
            muted = true;
            speaking = null;
            position = null;
            inbox.clear();
            if (room != null) room.listeners.remove(player, this);
            room = null;
            requested = "";
        }

        public synchronized void retire() {
            retired = true;
            leave();
        }

        // Called only by this player's region task. No cross-region Bukkit calls or nested member locks.
        public void tick(@NonNull Position here, @NonNull Consumer<VoicePacket> send) {
            tick(here, ignored -> false, send);
        }

        public void tick(@NonNull Position here, @NonNull Predicate<PlayerAccess> allowed, @NonNull Consumer<VoicePacket> send) {
            final long membership;
            final byte[] frame;
            final Room current;
            synchronized (this) {
                if (!joined()) return;
                membership = joined;
                current = requested.isEmpty() ? nearby : groups.get(requested);
            }
            // Do not hold the audio inbox lock while running a server-side script.
            boolean granted = current == nearby || current != null && current.condition != null && allowed.test(current.condition);
            synchronized (this) {
                if (joined != membership) return;
                if (!granted || room == null && !current.add(this)) {
                    rejected++;
                    leave();
                    send.accept(new VoicePacket(DENIED, membership, ++sequence, null));
                    return;
                }
                room = current;
                position = here;
                frame = here.time - captured <= FRESH ? speaking : null;
                speaking = null;
            }
            if (ack == 0 || here.time - ack >= 1_000_000_000L) {
                send.accept(new VoicePacket(ACK, membership, ++sequence, null));
                ack = here.time;
            }
            if (frame != null) {
                int count = 0;
                for (val target : current.listeners.values()) {
                    if (target == this || target.room != current || !reachable(current, here, target.position)) continue;
                    if (target.inbox.offer(new Audio(this, membership, target.joined, here.time, frame))
                        && ++count >= maxReceivers) break;
                }
            }
            byte[] mixed = null;
            for (int i = 0; i < 4; i++) {
                val audio = inbox.poll();
                if (audio == null) break;
                val origin = audio.source;
                if (audio.targetId != membership || audio.sourceId != origin.joined || origin.muted || origin.room != current
                    || here.time - audio.time > FRESH || !reachable(current, here, origin.position)) continue;
                if (mixed == null) mixed = audio.pcm.clone();
                else mix(mixed, audio.pcm);
            }
            if (mixed != null && joined == membership) {
                send.accept(new VoicePacket(FRAME, membership, ++sequence, mixed));
                delivered++;
            }
        }

        public @NonNull String state() {
            val current = room;
            int participants = nearby.listeners.size();
            for (val group : groups.values()) participants += group.listeners.size();
            return "{\"enabled\":true,\"participants\":" + participants + ",\"joined\":" + (current != null && joined())
                + ",\"channel\":\"" + (current == null ? "" : current.id) + "\""
                + ",\"channel-participants\":" + (current == null ? 0 : current.listeners.size())
                + ",\"muted\":" + muted + ",\"received\":" + received + ",\"delivered\":" + delivered
                + ",\"rejected\":" + rejected + "}";
        }
    }

    private static void mix(@NonNull byte[] output, @NonNull byte[] input) {
        for (int i = 0; i < FRAME_BYTES; i += 2) {
            int sum = (output[i] & 255) + (output[i + 1] << 8) + (input[i] & 255) + (input[i + 1] << 8);
            int sample = (int) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum));
            output[i] = (byte) sample;
            output[i + 1] = (byte) (sample >> 8);
        }
    }
}
