package pers.neige.engine.common.network;

import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** A presentation request for one observer, never a world edit. */
public record BlockModelCommand(@NonNull String id, int x, int y, int z, boolean replace) {
    public static @Nullable BlockModelCommand parse(@NonNull String input) {
        val fields = input.trim().split("\\s+", 6);
        boolean replace = fields.length == 5 && "replace".equals(fields[4]) && !"restore".equals(fields[0]);
        if (fields.length != 4 && !replace) return null;
        try {
            return new BlockModelCommand(fields[0], Integer.parseInt(fields[1]), Integer.parseInt(fields[2]),
                Integer.parseInt(fields[3]), replace);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }
}
