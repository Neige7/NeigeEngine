package pers.neige.engine.client.gui.component;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Cached horizontal spans. A solid rectangle and its gradient take just one draw. */
final class GuiFill {
    record Span(int x, int y, int width, int height) {}
    private final @NonNull String shape;
    private final int radius, border, interval, end;
    private final @NonNull int[] colors;
    private final boolean gradient;
    private int cachedWidth, cachedHeight;
    private @NonNull List<Span> spans = List.of();

    static @Nullable GuiFill parse(@Nullable JsonElement data) {
        if (data == null || data.isJsonNull()) return null;
        try {
            return new GuiFill(data);
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException invalid) {
            return null;
        }
    }

    private GuiFill(@NonNull JsonElement data) {
        val options = data.isJsonObject() ? data.getAsJsonObject() : new com.google.gson.JsonObject();
        shape = options.has("shape") ? options.get("shape").getAsString() : "rectangle";
        radius = options.has("radius") ? Math.clamp(options.get("radius").getAsInt(), 0, 1024) : 4;
        border = options.has("border") ? Math.clamp(options.get("border").getAsInt(), 0, 1024) : 0;
        interval = options.has("frame-ticks") ? Math.clamp(options.get("frame-ticks").getAsInt(), 1, 72000) : 10;
        if (options.has("colors")) {
            val list = options.get("colors").getAsJsonArray();
            if (list.isEmpty() || list.size() > 256) throw new IllegalArgumentException("Invalid color timeline");
            colors = new int[list.size()];
            for (int i = 0; i < colors.length; i++) colors[i] = color(list.get(i));
        } else {
            colors = new int[]{color(data.isJsonObject() ? options.get("color") : data)};
        }
        gradient = options.has("end-color");
        end = gradient ? color(options.get("end-color")) : 0;
    }

    private static int color(@Nullable JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) throw new IllegalArgumentException("Missing fill color");
        val text = value.getAsString();
        if (text.startsWith("#")) return Integer.parseUnsignedInt(text.substring(1), 16);
        return Long.decode(text).intValue();
    }

    int color(long tick) {
        if (colors.length == 1) return colors[0];
        int index = (int) (tick / interval % colors.length);
        return mix(colors[index], colors[(index + 1) % colors.length], tick % interval / (float) interval);
    }

    int at(int start, int row, int height) {
        return gradient ? mix(start, end, row / (float) height) : start;
    }

    private static int mix(int start, int end, float t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = start >>> shift & 255, b = end >>> shift & 255;
            result |= Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    @NonNull List<Span> spans(int width, int height) {
        if (width <= 0 || height <= 0) return List.of();
        if (width == cachedWidth && height == cachedHeight) return spans;
        cachedWidth = width;
        cachedHeight = height;
        if (height > 1024 || shape.equals("rectangle") && border == 0) {
            return spans = List.of(new Span(0, 0, width, height));
        }
        val result = new ArrayList<Span>();
        for (int y = 0; y < height; y++) {
            int edge = edge(width, height, y, 0);
            int inner = border > 0 && y >= border && y < height - border && 2 * border < width
                ? border + edge(width - border * 2, height - border * 2, y - border, border) : width;
            if (inner >= width - inner) {
                if (2 * edge < width) result.add(new Span(edge, y, width - 2 * edge, 1));
            } else if (inner > edge) {
                result.add(new Span(edge, y, inner - edge, 1));
                result.add(new Span(width - inner, y, inner - edge, 1));
            }
        }
        return spans = List.copyOf(result);
    }

    private int edge(int w, int h, int y, int inset) {
        double center = Math.abs(y + 0.5 - h / 2.0);
        return switch (shape) {
            case "ellipse", "circle" -> (int) Math.round(w * (1 - Math.sqrt(1 - 4 * center * center / h / h)) / 2);
            case "diamond" -> (int) (center * w / h);
            case "rounded" -> {
                double r = Math.clamp(radius - inset, 0, Math.min(w, h) / 2);
                double d = Math.max(0, center - h / 2.0 + r);
                yield (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
            }
            default -> 0;
        };
    }
}
