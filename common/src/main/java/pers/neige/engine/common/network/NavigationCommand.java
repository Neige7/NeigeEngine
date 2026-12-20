package pers.neige.engine.common.network;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** One local destination. Relative coordinates are resolved once, at the viewer's feet. */
public record NavigationCommand(boolean stop, @Nullable UUID entity, double x, double y, double z, double radius) {
    /** Split only the style reference. Resolve the destination later at the viewer's feet. */
    @ApiStatus.Internal
    public record Styled(@NonNull String style, @NonNull String command) {
        public static @Nullable Styled fromAction(@NonNull String content) {
            val parts = content.strip().split("\\s+", 2);
            return parts.length == 2 ? of(parts[0], parts[1]) : null;
        }

        public static @Nullable Styled fromPacket(@NonNull NbtCompound data) {
            val style = data.get("style");
            val command = data.get("command");
            return style != null && style.value() instanceof String id
                && command != null && command.value() instanceof String text ? of(id, text) : null;
        }

        private static @Nullable Styled of(@NonNull String style, @NonNull String command) {
            if (!NavigationStyle.validId(style) || command.length() > 128) return null;
            val text = command.trim();
            return text.isEmpty() || "stop".equals(text) ? null : new Styled(style, text);
        }
    }

    public static @Nullable NavigationCommand parse(@NonNull String text, double x, double y, double z) {
        if (text.length() > 128) return null;
        val parts = text.trim().split("\\s+");
        if (parts.length == 1 && parts[0].equals("stop")) return new NavigationCommand(true, null, 0, 0, 0, 0);
        boolean follow = parts[0].equals("entity");
        int required = follow ? 2 : 3;
        if (parts.length < required || parts.length > required + 1) return null;
        try {
            double radius = parts.length == required ? 1.5 : Double.parseDouble(parts[required]);
            if (!(radius >= 0.25 && radius <= 32)) return null;
            if (follow) {
                val uuid = UUID.fromString(parts[1]);
                if (!uuid.toString().equalsIgnoreCase(parts[1])) return null;
                return new NavigationCommand(false, uuid, 0, 0, 0, radius);
            }
            double tx = coordinate(parts[0], x), ty = coordinate(parts[1], y), tz = coordinate(parts[2], z);
            if (!(Math.abs(tx) <= 30_000_000 && Math.abs(ty) <= 2048 && Math.abs(tz) <= 30_000_000)) return null;
            return new NavigationCommand(false, null, tx, ty, tz, radius);
        } catch (IllegalArgumentException failure) {
            return null;
        }
    }

    private static double coordinate(@NonNull String input, double origin) {
        if (!input.startsWith("~")) return Double.parseDouble(input);
        return input.length() == 1 ? origin : origin + Double.parseDouble(input.substring(1));
    }
}
