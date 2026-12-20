package pers.neige.engine.common.network;

import java.util.Locale;
import lombok.NonNull;
import pers.neige.engine.common.nbt.NbtCompound;

/** Server presets select a local program branch, never a shader source or filename. */
public record ScreenShader(@NonNull Mode mode, float intensity) {
    public enum Mode { GRAYSCALE, SEPIA, INVERT, FROST, PIXELATE, RIPPLE }

    public static @NonNull ScreenShader parse(@NonNull NbtCompound source) {
        double value = source.getDouble("intensity", source.contains("intensity") ? Double.NaN : 1);
        if (!(value > 0 && value <= 1) || (float) value == 0) throw new IllegalArgumentException("intensity");
        return new ScreenShader(Mode.valueOf(source.getString("shader", "").toUpperCase(Locale.ROOT)), (float) value);
    }
}
