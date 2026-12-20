package pers.neige.engine.common.network;

import java.util.List;
import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;

/** The server validates each public preset before swapping catalogs. No player state is stored here. */
public record EnvironmentPreset(@NonNull Weather weather, int time, int fogColor, float fogStart, float fogEnd,
                                boolean hideClouds, int duration, @NonNull List<String> skybox) {
    private static final @NonNull List<String> FACES = List.of("east", "west", "up", "down", "south", "north");
    public enum Weather { INHERIT, CLEAR, RAIN, SNOW }

    /** Preserve the constructor used by integrations built before sky textures were supported. */
    public EnvironmentPreset(@NonNull Weather weather, int time, int fogColor, float fogStart, float fogEnd,
                             boolean hideClouds, int duration) {
        this(weather, time, fogColor, fogStart, fogEnd, hideClouds, duration, List.of());
    }

    public static @NonNull EnvironmentPreset parse(@NonNull NbtCompound source) {
        val weather = Weather.valueOf(source.getString("weather", "inherit").toUpperCase(Locale.ROOT));
        int time = integer(source, "time", 0, 23999, -1);
        int duration = integer(source, "duration-ticks", 1, 72000, 60);
        int color = -1;
        if (source.contains("fog-color")) {
            val text = source.getString("fog-color", "");
            if (!text.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("fog-color");
            color = Integer.parseInt(text.substring(1), 16);
        }
        float start = 0, end = -1;
        if (source.contains("fog-start") || source.contains("fog-end")) {
            start = (float) source.getDouble("fog-start", source.contains("fog-start") ? Double.NaN : 0);
            end = (float) source.getDouble("fog-end", Double.NaN);
            if (!(0 <= start && start < end && end <= 512)) throw new IllegalArgumentException("fog-start / fog-end");
        }
        boolean hide = source.getBoolean("hide-clouds", false);
        if (source.contains("hide-clouds") && source.getBoolean("hide-clouds", true) != hide) {
            throw new IllegalArgumentException("hide-clouds");
        }
        val faces = faces(source);
        if (weather == Weather.INHERIT && time < 0 && color < 0 && end < 0 && !hide && faces.isEmpty()) {
            throw new IllegalArgumentException("empty environment");
        }
        return new EnvironmentPreset(weather, time, color, start, end, hide, duration, faces);
    }

    private static @NonNull List<String> faces(@NonNull NbtCompound source) {
        if (!source.contains("skybox")) return List.of();
        val sky = source.getCompound("skybox");
        if (sky == null || sky.values().size() != FACES.size()) throw new IllegalArgumentException("skybox");
        return FACES.stream().map(name -> {
            val path = sky.getString(name, "");
            if (path.length() > 256 || !path.matches("[a-z0-9._-]+:[a-z0-9._-]+(/[a-z0-9._-]+)*\\.png")
                || path.contains("..") || path.contains("/./")) throw new IllegalArgumentException("skybox." + name);
            return path;
        }).toList();
    }

    private static int integer(@NonNull NbtCompound source, @NonNull String key, int min, int max, int fallback) {
        if (!source.contains(key)) return fallback;
        double value = source.getDouble(key, Double.NaN);
        if (!(value >= min && value <= max && value == (int) value)) throw new IllegalArgumentException(key);
        return (int) value;
    }
}
