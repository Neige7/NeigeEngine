package pers.neige.engine.common.network;

import java.util.Map;
import lombok.NonNull;
import lombok.val;

/** World GIF rotation in degrees. Shared by YAML validation and client playback. */
public record GifFacing(boolean fixed, float yaw, float pitch, float roll) {
    public static @NonNull GifFacing parse(@NonNull Map<?, ?> data) {
        val mode = data.containsKey("facing") ? data.get("facing") : "camera";
        boolean fixed = "fixed".equals(mode);
        if (!fixed && !"camera".equals(mode)) throw new IllegalArgumentException("facing 应为 camera 或 fixed");
        if (!fixed && (data.containsKey("yaw") || data.containsKey("pitch"))) {
            throw new IllegalArgumentException("yaw 和 pitch 仅可用于 facing: fixed");
        }
        val pitch = degrees(data, "pitch");
        if (Math.abs(pitch) > 90) throw new IllegalArgumentException("pitch 应在 -90 到 90 度之间");
        return new GifFacing(fixed, (float) (degrees(data, "yaw") % 360), (float) pitch,
            (float) (degrees(data, "roll") % 360));
    }

    private static double degrees(@NonNull Map<?, ?> data, @NonNull String field) {
        if (!data.containsKey(field)) return 0;
        val raw = data.get(field);
        try {
            // Older GIFs also accepted a quoted numeric roll.
            double value = raw instanceof Number number ? number.doubleValue()
                : raw instanceof String text ? Double.parseDouble(text) : Double.NaN;
            if (Double.isFinite(value)) return value;
        } catch (NumberFormatException ignored) {
            // Report the field name to the configuration owner below.
        }
        throw new IllegalArgumentException(field + " 应为有限角度值");
    }
}
