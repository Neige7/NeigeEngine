package pers.neige.engine.client.gui;

/**
 * Device-space scrollbar geometry shared by XML/YAML layouts and client surfaces.
 * The range describes the thumb's travel, not its height. Each drag remembers the
 * exact point initially grabbed. Degenerate ranges are inert.
 */
public final class PixelScroll {
    private final int limit;
    private final int step;
    private final int travel;
    private int offset;
    private double remainder;
    private double grab = Double.NaN;
    public PixelScroll(int limit, int step, int travel) {
        if (limit < 0 || travel < 0 || step <= 0) throw new IllegalArgumentException("invalid scrollbar");
        this.limit = limit;
        this.step = step;
        this.travel = travel;
    }
    public int limit() { return limit; }
    public int travel() { return travel; }
    public int offset() { return offset; }
    public void offset(int value) { offset = Math.clamp(value, 0, limit); }
    public int thumb() {
        return limit == 0 ? 0 : Math.toIntExact(Math.round(offset * (double) travel / limit));
    }
    public boolean wheel(double ticks) {
        if (!Double.isFinite(ticks) || ticks == 0 || limit == 0) return false;
        if (Math.signum(ticks) != Math.signum(remainder)) remainder = 0;
        double by = Math.clamp(ticks, -100d, 100d) * step + remainder;
        long move = (long) by;
        remainder = by - move;
        offset = Math.clamp((long) offset - move, 0, limit);
        if (offset == limit && ticks < 0 || offset == 0 && ticks > 0) remainder = 0;
        return true;
    }
    public boolean press(double at, int height) {
        if (!Double.isFinite(at) || limit == 0 || travel == 0 || height <= 0) return false;
        double point = at - thumb();
        if (point < 0 || point >= height) return false;
        grab = point;
        remainder = 0;
        return true;
    }
    public boolean drag(double at) {
        if (!Double.isFinite(grab) || !Double.isFinite(at)) return false;
        double next = Math.clamp(at - grab, 0d, (double) travel);
        offset = Math.clamp(Math.round(next * limit / travel), 0, limit);
        return true;
    }
    public boolean release() {
        if (!Double.isFinite(grab)) return false;
        grab = Double.NaN;
        return true;
    }
}
