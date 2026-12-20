package pers.neige.engine.client.gui.component;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Stable cell indices preserve slot identity when a component is temporarily hidden. */
public record CellLayout(int columns, int width, int height, int gapX, int gapY, int padding) {
    public static @Nullable CellLayout parse(@NonNull JsonObject component) {
        if (!component.has("layout") || !component.get("layout").isJsonObject()) return null;
        val data = component.getAsJsonObject("layout");
        val mode = data.has("mode") && data.get("mode").isJsonPrimitive() ? data.get("mode").getAsString() : "vertical";
        int columns = switch (mode) {
            case "vertical" -> 1;
            case "horizontal" -> Integer.MAX_VALUE;
            case "grid" -> size(data, "columns");
            default -> -1;
        };
        int width = size(data, "cell-width"), height = size(data, "cell-height");
        if (columns < 0 || columns != 1 && width == 0 || columns != Integer.MAX_VALUE && height == 0) return null;
        return new CellLayout(columns, width, height, size(data, "gap-x"), size(data, "gap-y"), size(data, "padding"));
    }

    private static int size(@NonNull JsonObject data, @NonNull String key) {
        if (!data.has(key) || !data.get(key).isJsonPrimitive()) return 0;
        try {
            return Math.clamp(data.get(key).getAsInt(), 0, 8192);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public int across(int available) {
        return columns > 0 ? columns : Math.max(1, (available - 2 * padding + gapX) / (width + gapX));
    }

    public int x(int index, int across) { return padding + index % across * (width + gapX); }
    public int y(int index, int across) { return padding + index / across * (height + gapY); }
}
