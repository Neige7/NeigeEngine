package pers.neige.engine.client.platform;

/** Java 17 equivalents of the clamp overloads used by the shared renderer. */
public final class Numbers {
    private Numbers() {}

    public static int ceilDiv(int value, int divisor) {
        return (int) -Math.floorDiv(-(long) value, divisor);
    }

    public static int abgr(int argb) {
        return (argb & 0xff00ff00) | ((argb >> 16) & 255) | ((argb & 255) << 16);
    }

    public static int clamp(long value, int min, int max) {
        if (min > max) throw new IllegalArgumentException();
        return (int) Math.min(max, Math.max(min, value));
    }

    public static long clamp(long value, long min, long max) {
        if (min > max) throw new IllegalArgumentException();
        return Math.min(max, Math.max(min, value));
    }

    public static float clamp(float value, float min, float max) {
        if (!(min <= max)) throw new IllegalArgumentException();
        return Math.min(max, Math.max(min, value));
    }

    public static double clamp(double value, double min, double max) {
        if (!(min <= max)) throw new IllegalArgumentException();
        return Math.min(max, Math.max(min, value));
    }
}
