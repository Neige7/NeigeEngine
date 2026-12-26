package pers.neige.engine.client.effect.screen;

import java.util.HashSet;
import java.util.Locale;
import lombok.NonNull;

/** Values in logical pixels, game blocks and an optional limit on the longest side. */
record GlowProfile(boolean enabled, boolean models, float strength, float radius, int quality,
                   int passes, float range, int resolution) {
    // A model can opt in before a global start. An explicit stop disables both sources.
    static final GlowProfile OFF = new GlowProfile(false, true, 1.2f, 3, 2, 2, 24, 1920);

    GlowProfile {
        if (!(strength >= 0 && strength <= 16 && radius > 0 && radius <= 128 &&
              quality >= 1 && quality <= 4 && passes >= 1 && passes <= 16 &&
              range >= 0 && range <= 1024 && (resolution == 0 || resolution >= 64 && resolution <= 8192))) {
            throw new IllegalArgumentException("Invalid entity glow settings");
        }
    }

    int iterations() { return Math.min(6, passes); }

    // A constant wide step produces visible replicas of thin emitters. Use unequal
    // tap spacings at maximum quality, keeping the same sum of squared radii.
    private static final int[] WIDE = {12,14,17,19,20,22};
    private static final float UNIT = (float)Math.sqrt(6.0/(144+196+289+361+400+484));
    float radiusAt(int iteration) {
        float step = Math.max(0.5f, radius);
        return iterations() == WIDE.length && step > 6 ? step * UNIT * WIDE[iteration] : step;
    }

    int reach(int iteration) {
        return (int)Math.ceil(radiusAt(iteration) * 1.231f) + 1;
    }

    int margin() {
        int pixels = 3;
        for (int i = 0; i < iterations(); i++) pixels += reach(i);
        return pixels;
    }

    int divisor(int width, int height) {
        int side = Math.max(width, height);
        return resolution == 0 ? quality : Math.max(quality, Math.ceilDiv(side, resolution));
    }

    boolean within(float x, float y, float z) {
        return enabled && inRange(x, y, z);
    }

    boolean inRange(float x, float y, float z) {
        return strength > 0 && Float.isFinite(x + y + z)
                && (range == 0 || x * x + y * y + z * z <= range * range);
    }

    GlowProfile change(@NonNull String command) {
        if (command.length() > 512) throw new IllegalArgumentException("Glow command");
        boolean emit = enabled, allowModels = models;
        float gain = strength, size = radius, capture = range;
        int downsample = quality, count = passes, limit = resolution;
        String[] tokens = command.split("@", -1);
        if (command.equals("stop")) tokens = new String[]{"set", "enable=false"};
        else if (command.equals("start")) tokens = new String[]{"set", "enable=true"};
        else if (tokens.length == 2 && !tokens[0].equals("set"))
            tokens = new String[]{"set", tokens[0] + "=" + tokens[1]};
        if (tokens.length < 2 || !tokens[0].equals("set")) throw new IllegalArgumentException("Glow action");
        var seen = new HashSet<String>();
        for (int i = 1; i < tokens.length; i++) {
            int split = tokens[i].indexOf('=');
            if (split <= 0) throw new IllegalArgumentException("Glow parameter");
            String name = tokens[i].substring(0, split).toLowerCase(Locale.ROOT);
            if (name.equals("renderrange")) name = "range";
            if (!seen.add(name)) throw new IllegalArgumentException("Duplicate glow parameter");
            String value = tokens[i].substring(split + 1);
            switch (name) {
                case "enable" -> {
                    if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException("Glow enable");
                    allowModels = emit = Boolean.parseBoolean(value);
                }
                case "strength" -> gain = Float.parseFloat(value);
                case "radius" -> size = Float.parseFloat(value);
                case "quality" -> downsample = Integer.parseInt(value);
                case "passes" -> count = Integer.parseInt(value);
                case "range" -> capture = Float.parseFloat(value);
                case "maxresolution" -> limit = Integer.parseInt(value);
                default -> throw new IllegalArgumentException("Unknown glow parameter");
            }
        }
        return new GlowProfile(emit, allowModels, gain, size, downsample, count, capture, limit);
    }
}
