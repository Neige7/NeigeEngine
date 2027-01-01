package pers.neige.engine.client.gui.component;

import lombok.NonNull;

/** All positions are scaled GUI pixels and widths come from the sequences sent to the renderer. */
record TextLayout(@NonNull String align, boolean wrap, boolean clip, boolean button) {
    /** Intersect in screen space, then return to the component's local coordinates. */
    static @NonNull GuiBounds visible(@NonNull GuiBounds box, float sx, float tx, int left, int right) {
        if (!(sx > 0) || !Float.isFinite(sx) || !Float.isFinite(tx)) return box;
        int x = Math.max(box.x(), (int) Math.ceil((left - tx) / sx));
        int edge = (int) Math.floor((right - tx) / sx);
        int width = (int) Math.max(0L, Math.min((long) box.x() + box.width(), edge) - x);
        return new GuiBounds(x, box.y(), width, box.height());
    }

    static <T> int[] measure(@NonNull java.util.List<T> lines, @NonNull java.util.function.ToIntFunction<T> width) {
        int[] measured = new int[lines.size()];
        for (int i = 0; i < measured.length; i++) measured[i] = width.applyAsInt(lines.get(i));
        return measured;
    }

    static float fit(float requested, int available, int[] widths) {
        if (available <= 0) return 0;
        int widest = 0;
        for (int width : widths) widest = Math.max(widest, width);
        return widest == 0 ? requested : Math.min(requested, (float) available / widest);
    }

    float origin(@NonNull GuiBounds box, float width) {
        if (box.width() <= 0) return box.x();
        return box.x() + switch (align) {
            case "center" -> (box.width() - width) * 0.5F;
            case "right" -> box.width() - width;
            default -> 0.0F;
        };
    }

    int origin(@NonNull GuiBounds box, int width) {
        if (box.width() <= 0) return box.x();
        return box.x() + switch (align) {
            case "center" -> (box.width() - width) / 2;
            case "right" -> box.width() - width;
            default -> 0;
        };
    }

    int top(@NonNull GuiBounds box, int textHeight) {
        return box.y() + (button ? (box.height() - textHeight) / 2 : 0);
    }

    int limit(int width) {
        return wrap && width > 0 ? width : Integer.MAX_VALUE;
    }

    boolean visible(@NonNull GuiBounds box, int y, int lineHeight) {
        return !clip || box.width() > 0 && box.height() > 0
            && y < box.y() + box.height() && y + lineHeight > box.y();
    }
}
