package pers.neige.engine.common.network;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Arguments of the camera Action. Validate before sending and before changing a local draft. */
public sealed interface CameraCommand {
    enum Control implements CameraCommand { RECORD, FINISH, PLAY, STOP, CLEAR }
    record Focus(@NonNull String preset, @Nullable UUID entity, double x, double y, double z) implements CameraCommand {}
    record Mark(int tick) implements CameraCommand {}
    record Edit(int tick, @NonNull String field, double value) implements CameraCommand {}
    record Remove(int tick) implements CameraCommand {}

    // Leave one tick for the final pose within the existing 72000-tick camera limit.
    int MAX_TICK = 71999;

    static @NonNull CameraCommand parse(@NonNull String content) {
        if (content.length() > 256) throw new IllegalArgumentException("Camera command length");
        val parts = content.trim().split("\\s+");
        if (parts.length == 1) {
            return switch (parts[0]) {
                case "record" -> Control.RECORD;
                case "mark" -> new Mark(-1);
                case "finish" -> Control.FINISH;
                case "play" -> Control.PLAY;
                case "stop" -> Control.STOP;
                case "clear" -> Control.CLEAR;
                default -> throw new IllegalArgumentException("Camera operation");
            };
        }
        if ("focus".equals(parts[0])) {
            if (parts.length == 3) {
                val id = UUID.fromString(parts[2]);
                if (!id.toString().equalsIgnoreCase(parts[2])) throw new IllegalArgumentException("Camera UUID");
                return new Focus(parts[1], id, 0, 0, 0);
            }
            if (parts.length == 5) {
                return new Focus(parts[1], null, coordinate(parts[2]), coordinate(parts[3]), coordinate(parts[4]));
            }
        }
        if (parts.length == 2 && "mark".equals(parts[0])) return new Mark(tick(parts[1]));
        if (parts.length == 2 && "remove".equals(parts[0])) return new Remove(tick(parts[1]));
        if (parts.length == 4 && "edit".equals(parts[0])) {
            double value = switch (parts[2]) {
                case "tick" -> tick(parts[3]);
                case "x", "y", "z" -> coordinate(parts[3]);
                case "yaw", "roll" -> number(parts[3], -3600, 3600);
                case "pitch" -> number(parts[3], -90, 90);
                case "fov-scale" -> number(parts[3], 0.1, 2);
                default -> throw new IllegalArgumentException("Camera field");
            };
            return new Edit(tick(parts[1]), parts[2], value);
        }
        throw new IllegalArgumentException("Camera arguments");
    }

    private static int tick(@NonNull String text) {
        int value = Integer.parseInt(text);
        if (value < 0 || value > MAX_TICK) throw new IllegalArgumentException("Camera tick");
        return value;
    }

    private static double coordinate(@NonNull String text) {
        return number(text, -30000000, 30000000);
    }

    private static double number(@NonNull String text, double min, double max) {
        double value = Double.parseDouble(text);
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Camera number");
        return value;
    }
}
