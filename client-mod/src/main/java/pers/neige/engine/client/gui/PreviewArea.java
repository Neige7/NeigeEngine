package pers.neige.engine.client.gui;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import pers.neige.engine.client.gui.component.GuiBounds;

/** Stage-local half-open hit area. Keep the old area until input has seen the next paint. */
record PreviewArea(int left, int top, int right, int bottom) {
    static PreviewArea of(GuiBounds box) {
        return new PreviewArea(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
    }

    PreviewArea clip(GuiBounds box) {
        return new PreviewArea(Math.max(left, box.x()), Math.max(top, box.y()),
            Math.min(right, box.x() + box.width()), Math.min(bottom, box.y() + box.height()));
    }

    boolean contains(double x, double y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    /** An icon may own hover even when it passes clicks to the next layer. */
    static <T> T hover(Iterable<T> frontToBack, Predicate<T> hit, Predicate<T> preview, Predicate<T> blocks) {
        for (T part : frontToBack) {
            if (!hit.test(part)) continue;
            if (preview.test(part)) return part;
            if (blocks.test(part)) break;
        }
        return null;
    }

    static boolean stale(PreviewArea painted, PreviewArea now, double x, double y, BooleanSupplier current) {
        if (painted != null && painted.contains(x, y)) return !painted.equals(now) || !current.getAsBoolean();
        return now != null && now.contains(x, y);
    }
}
