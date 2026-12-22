package pers.neige.engine.client.effect;

import java.util.Locale;
import lombok.NonNull;
import lombok.val;

/** Resolve the curve once while compiling the key, never by name in a render pass. */
enum MolangEasing {
    SINE, QUAD, CUBIC, QUART, QUINT, EXPO, CIRC, BACK, ELASTIC, BOUNCE;

    static Molang.@NonNull Expression compile(@NonNull String name, Molang.@NonNull Expression start,
                                              Molang.@NonNull Expression end, Molang.@NonNull Expression progress) {
        int suffix = name.lastIndexOf('_');
        val curve = valueOf(name.substring(suffix + 1).toUpperCase(Locale.ROOT));
        int mode = switch (name.substring(0, suffix)) {
            case "ease_in" -> 0;
            case "ease_out" -> 1;
            case "ease_in_out" -> 2;
            default -> throw new IllegalArgumentException("unknown easing function");
        };
        return c -> {
            float a = start.eval(c), b = end.eval(c), t = progress.eval(c);
            return a + (b - a) * (float) curve.apply(mode, t);
        };
    }

    private double apply(int mode, double t) {
        if (t == 0 || t == 1) return t;
        if (mode == 0) return in(t, false);
        if (mode == 1) return 1 - in(1 - t, false);
        return t < .5 ? in(2 * t, true) * .5 : 1 - in(2 - 2 * t, true) * .5;
    }

    private double in(double t, boolean both) {
        return switch (this) {
            case SINE -> 1 - Math.cos(t * Math.PI / 2);
            case QUAD -> t * t;
            case CUBIC -> t * t * t;
            case QUART -> t * t * t * t;
            case QUINT -> t * t * t * t * t;
            case EXPO -> Math.pow(2, 10 * t - 10);
            case CIRC -> 1 - Math.sqrt(1 - t * t);
            case BACK -> t * t * (t + 1.70158 * (both ? 1.525 : 1) * (t - 1));
            case ELASTIC -> Math.pow(2, 10 * t - 10) * Math.cos((10 * t - 10) * 2 * Math.PI / (both ? 4.5 : 3));
            case BOUNCE -> 1 - bounce(1 - t);
        };
    }

    private static double bounce(double t) {
        if (t < 1 / 2.75) return 7.5625 * t * t;
        if (t < 2 / 2.75) return 7.5625 * square(t - 1.5 / 2.75) + .75;
        if (t < 2.5 / 2.75) return 7.5625 * square(t - 2.25 / 2.75) + .9375;
        return 7.5625 * square(t - 2.625 / 2.75) + .984375;
    }

    private static double square(double value) { return value * value; }
}
