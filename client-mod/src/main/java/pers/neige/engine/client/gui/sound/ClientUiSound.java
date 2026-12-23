package pers.neige.engine.client.gui.sound;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side UI sound player with per-sound millisecond cooldown.
 * Missing sound events are silently ignored so optional sound packs never spam logs.
 */
public final class ClientUiSound {
    private static final @NonNull Map<String, Long> LAST_PLAYED_MS = new ConcurrentHashMap<>();
    private static final @NonNull AtomicLong PLAYED_COUNT = new AtomicLong();
    private static final @NonNull Deque<String> RECENT_EVENTS = new ArrayDeque<>();

    private ClientUiSound() {
    }

    /** Plays a 2D UI sound on the client thread with default volume/pitch and no cooldown. */
    public static boolean play(@Nullable String soundId) {
        return play(soundId, 1.0F, 1.0F, 0L);
    }

    /**
     * Plays a 2D UI sound using {@link SimpleSoundInstance#forUI}.
     *
     * @param rawId      namespaced sound event id (defaults to {@code neigeengine:} if unqualified)
     * @param volume     gain clamped to [0, 4]
     * @param pitch      pitch clamped to [0.5, 2.0]
     * @param cooldownMs minimum interval between successive plays of the same sound id
     * @return true if the sound event existed and was submitted to the sound manager
     */
    public static boolean play(@Nullable String rawId, float volume, float pitch, long cooldownMs) {
        if (rawId == null || rawId.isBlank()) return false;
        String trimmed = rawId.trim();
        Identifier location = Identifier.tryParse(
            trimmed.contains(":") ? trimmed : "neigeengine:" + trimmed);
        if (location == null) return false;
        String key = location.toString();

        long now = System.nanoTime() / 1_000_000L;
        if (cooldownMs > 0L) {
            Long prev = LAST_PLAYED_MS.get(key);
            if (prev != null && now - prev < cooldownMs) return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || client.getSoundManager() == null) return false;
        var soundManager = client.getSoundManager();
        if (soundManager.getSoundEvent(location) == null) return false;

        LAST_PLAYED_MS.put(key, now);
        float safeVolume = Math.max(0.0F, Math.min(4.0F, Float.isFinite(volume) ? volume : 1.0F));
        float safePitch = Math.max(0.5F, Math.min(2.0F, Float.isFinite(pitch) ? pitch : 1.0F));
        SoundEvent event = SoundEvent.createVariableRangeEvent(location);
        soundManager.play(SimpleSoundInstance.forUI(event, safePitch, safeVolume));
        PLAYED_COUNT.incrementAndGet();
        record(key);
        return true;
    }

    /** Parses whitespace-separated arguments: {@code <soundId> [volume=1.0] [pitch=1.0] [cooldownMs=0]}. */
    public static boolean playFromArgs(@Nullable String content) {
        if (content == null || content.isBlank()) return false;
        String[] parts = content.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isBlank()) return false;
        float volume = parts.length > 1 ? parseFloat(parts[1], 1.0F) : 1.0F;
        float pitch = parts.length > 2 ? parseFloat(parts[2], 1.0F) : 1.0F;
        long cooldown = parts.length > 3 ? Math.max(0L, parseLong(parts[3], 0L)) : 0L;
        return play(parts[0], volume, pitch, cooldown);
    }

    public static void clear() {
        LAST_PLAYED_MS.clear();
        PLAYED_COUNT.set(0);
        synchronized (RECENT_EVENTS) {
            RECENT_EVENTS.clear();
        }
    }

    public static @NonNull String recentJson() {
        StringBuilder sb = new StringBuilder("{\"count\":").append(PLAYED_COUNT.get()).append(",\"recent\":[");
        synchronized (RECENT_EVENTS) {
            int i = 0;
            for (String item : RECENT_EVENTS) {
                if (i++ > 0) sb.append(',');
                sb.append('"').append(item.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
            }
        }
        return sb.append("]}").toString();
    }

    private static void record(@NonNull String id) {
        synchronized (RECENT_EVENTS) {
            while (RECENT_EVENTS.size() >= 16) RECENT_EVENTS.removeFirst();
            RECENT_EVENTS.addLast(id);
        }
    }

    private static float parseFloat(@NonNull String raw, float fallback) {
        try { return Float.parseFloat(raw); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static long parseLong(@NonNull String raw, long fallback) {
        try { return Math.round(Double.parseDouble(raw)); }
        catch (NumberFormatException ignored) { return fallback; }
    }
}
