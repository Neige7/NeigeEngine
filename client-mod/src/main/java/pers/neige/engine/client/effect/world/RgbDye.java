package pers.neige.engine.client.effect.world;

import java.util.Map;

/** ARGB in both clients. The mask RGB channels are weights, its alpha is coverage. */
record RgbDye(int red, int green, int blue) {
    static final RgbDye NONE = new RgbDye(-1, -1, -1);

    static RgbDye from(Map<String, Integer> colors) {
        return new RgbDye(colors.getOrDefault("@r", -1), colors.getOrDefault("@g", -1), colors.getOrDefault("@b", -1));
    }

    int apply(int base, int mask) {
        int alpha = mask >>> 24;
        int r = mask >>> 16 & 255, g = mask >>> 8 & 255, b = mask & 255;
        int total = r + g + b;
        if (total == 0 || alpha == 0 || (base >>> 24) == 0) return base;
        int weight = Math.max(255, total);
        int result = base & 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int source = base >>> shift & 255;
            int tint = r * (red >>> shift & 255) + g * (green >>> shift & 255) + b * (blue >>> shift & 255);
            double strength = (double) alpha * (255 * total - tint) / (255 * 255 * weight);
            result |= (int) Math.round(source * (1 - strength)) << shift;
        }
        return result;
    }
}
