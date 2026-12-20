package pers.neige.engine.client.effect.screen;

import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;

/** A fixed, bounded timeline. The effect never changes the user's graphics settings. */
record ScreenPreset(int duration, int fadeIn, int fadeOut, @NonNull Transition transition,
                    int tint, int vignette, boolean blur, @NonNull String texture) {
    enum Transition { FADE, WIPE, CURTAIN }

    static @NonNull ScreenPreset read(@NonNull NbtCompound preset) {
        int duration = Math.clamp(preset.getInt("duration-ticks", 40), 1, 1200);
        int in = Math.clamp(preset.getInt("fade-in-ticks", 4), 0, duration / 2);
        int out = Math.clamp(preset.getInt("fade-out-ticks", 8), 0, duration - in);
        val transition = Transition.valueOf(preset.getString("transition", "fade").toUpperCase(Locale.ROOT));
        return new ScreenPreset(duration, in, out, transition, color(preset, "tint"), color(preset, "vignette"),
            preset.getBoolean("blur", false), preset.getString("texture", ""));
    }

    private static int color(@NonNull NbtCompound preset, @NonNull String field) {
        val value = preset.getString(field, "");
        if (!value.startsWith("#")) return preset.getInt(field, 0);
        if (value.length() != 7 && value.length() != 9) throw new IllegalArgumentException("Expected #RRGGBB or #AARRGGBB");
        int color = Integer.parseUnsignedInt(value.substring(1), 16);
        return value.length() == 7 ? 0xff000000 | color : color;
    }

    float progress(float time) {
        if (time < 0 || time >= duration) return 0;
        float amount = fadeIn == 0 ? 1 : Math.min(1, time / fadeIn);
        if (fadeOut > 0) amount = Math.min(amount, (duration - time) / fadeOut);
        return amount * amount * (3 - 2 * amount);
    }

    static boolean supportsTarget(int width, int height, boolean rgba8) {
        return rgba8 && width > 0 && height > 0 && (long) width * height <= 4096L * 2160;
    }

    static int opacity(int color, float amount) {
        return (Math.round((color >>> 24) * amount) << 24) | (color & 0xffffff);
    }

    static int mask(double x, double y) {
        double distance = Math.clamp((x * x + y * y - 0.14) / 1.35, 0, 1);
        return opacity(-1, (float) (distance * distance * (3 - 2 * distance)));
    }
}
