package pers.neige.engine.client.gui.overlay;

import lombok.RequiredArgsConstructor;

/** Animate absolute remaining bars, so an exact multiple means one full foreground bar. */
@RequiredArgsConstructor
final class HealthAnimation {
    private final int bars, perBar, duration;
    private double start, target, shown;
    private float maximum;
    private int elapsed, steps;

    boolean tick(float health, float max) {
        if (!(max > 0) || !Float.isFinite(max) || !Float.isFinite(health)) return false;
        double next = Math.clamp(health, 0, max) / capacity(max);
        if (maximum != max || duration == 0) {
            maximum = max;
            shown = target = next;
            steps = elapsed = 0;
        } else if (target != next) {
            start = shown;
            target = next;
            // Smoothstep peaks at 1.5 times its average speed. Give each crossed bar at least one tick.
            steps = Math.max(duration, (int) Math.ceil(Math.abs(start - target) * 1.5));
            elapsed = 0;
        }
        if (elapsed >= steps) return false;
        double t = ++elapsed / (double) steps;
        shown = elapsed == steps ? target : start + (target - start) * t * t * (3 - 2 * t);
        return true;
    }

    private double capacity(float max) {
        return perBar > 0 ? Math.max(max / 100.0, perBar) : max / (double) bars;
    }

    int count() { return (int) Math.ceil(shown - 1e-9); }
    int total() { return perBar > 0 ? (int) Math.ceil(maximum / capacity(maximum) - 1e-9) : bars; }
    double fraction() { return count() > 0 ? Math.clamp(shown - count() + 1, 0, 1) : 0; }
    boolean moving() { return elapsed < steps; }
}
