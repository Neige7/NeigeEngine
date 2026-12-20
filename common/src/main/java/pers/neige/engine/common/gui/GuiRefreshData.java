package pers.neige.engine.common.gui;

import java.util.Locale;
import java.util.Map;
import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Controls when client Evaluator results are invalidated and recomputed. */
public record GuiRefreshData(String mode, long tickCooldown, long frameCooldown) {
    public static final @NonNull GuiRefreshData DEFAULT = new GuiRefreshData("frame", 1, 1);

    public GuiRefreshData(@Nullable String mode, long tickCooldown, long frameCooldown) {
        this.mode = normalize(mode);
        this.tickCooldown = positive(tickCooldown);
        this.frameCooldown = positive(frameCooldown);
    }

    public boolean isDefault() {
        return equals(DEFAULT);
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound();
        if (!"frame".equals(mode)) tag.putString("mode", mode);
        if (tickCooldown != 1) tag.putLong("tick-cooldown", tickCooldown);
        if (frameCooldown != 1) tag.putLong("frame-cooldown", frameCooldown);
        return tag;
    }

    @NonNull
    public static GuiRefreshData fromNbt(@Nullable NbtCompound tag) {
        if (tag == null) return DEFAULT;
        return new GuiRefreshData(tag.getString("mode", "frame"),
            tag.getLong("tick-cooldown", 1), tag.getLong("frame-cooldown", 1));
    }

    /** Reads a refresh policy from the map form used by YAML/JSON component definitions. */
    @NonNull
    public static GuiRefreshData fromObject(@Nullable Object value) {
        if (!(value instanceof Map<?, ?> raw)) return DEFAULT;
        val mode = raw.get("mode");
        val tick = raw.get("tick-cooldown");
        val frame = raw.get("frame-cooldown");
        return new GuiRefreshData(mode == null ? "frame" : String.valueOf(mode),
            number(tick, 1), number(frame, 1));
    }

    private static long number(@Nullable Object value, long fallback) {
        if (value instanceof Number number) return number.longValue();
        if (value == null) return fallback;
        try { return Long.parseLong(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    @Override
    @NonNull
    public String mode() {
        return mode;
    }

    @NonNull
    private static String normalize(@Nullable String value) {
        if (value == null || value.isBlank()) return "frame";
        val mode = value.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        return switch (mode) {
            case "manual", "event", "never" -> "never";
            case "cooldown", "tick-cooldown", "tickcooldown" -> "tick-cooldown";
            case "frame-cooldown", "framecooldown" -> "frame-cooldown";
            case "tick" -> "tick";
            default -> "frame";
        };
    }

    private static long positive(long value) {
        return Math.max(1L, value);
    }
}
