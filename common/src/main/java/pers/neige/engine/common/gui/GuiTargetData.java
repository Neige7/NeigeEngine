package pers.neige.engine.common.gui;

import java.util.Locale;
import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Client-side target used to replace a vanilla screen or HUD surface. */
public record GuiTargetData(boolean enabled, String type, String match, String matchMode, int priority, boolean replace) {
    public static final @NonNull GuiTargetData DEFAULT = new GuiTargetData(false, "none", "", "contains", 0);

    public GuiTargetData(boolean enabled, @Nullable String type, @Nullable String match,
                         @Nullable String matchMode, int priority) {
        this(enabled, type, match, matchMode, priority, false);
    }

    public GuiTargetData(boolean enabled, @Nullable String type, @Nullable String match,
                         @Nullable String matchMode, int priority, boolean replace) {
        this.type = normalize(type, "none");
        this.match = match == null ? "" : match;
        this.matchMode = normalize(matchMode, "contains");
        this.enabled = !"none".equals(this.type) && enabled;
        this.priority = priority;
        this.replace = replace && canReplace(this.type);
    }

    private static boolean canReplace(@NonNull String type) {
        return switch (type) {
            case "chat", "death", "loading", "furnace", "hotbar" -> true;
            default -> false;
        };
    }

    public GuiTargetData(@Nullable String type, @Nullable String match, @Nullable String matchMode, int priority) {
        this(true, type, match, matchMode, priority);
    }

    public boolean active() {
        return enabled && !"none".equals(type);
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound();
        if (!enabled) return tag;
        // Older mods ignore unknown target types instead of drawing the new controls as decorations.
        tag.putString("type", replace ? "replace-" + type : type);
        if (!match.isEmpty()) tag.putString("match", match);
        if (!"contains".equals(matchMode)) tag.putString("match-mode", matchMode);
        if (priority != 0) tag.putInt("priority", priority);
        return tag;
    }

    @NonNull
    public static GuiTargetData fromNbt(@Nullable NbtCompound tag) {
        if (tag == null) return DEFAULT;
        val type = tag.getString("type", "none");
        boolean replace = type.startsWith("replace-") && canReplace(type.substring(8));
        return new GuiTargetData(true, replace ? type.substring(8) : type, tag.getString("match", ""),
            tag.getString("match-mode", "contains"), tag.getInt("priority", 0), replace);
    }

    @Override
    @NonNull
    public String type() {
        return type;
    }

    @Override
    @NonNull
    public String match() {
        return match;
    }

    @Override
    @NonNull
    public String matchMode() {
        return matchMode;
    }

    @NonNull
    private static String normalize(@Nullable String value, @NonNull String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
