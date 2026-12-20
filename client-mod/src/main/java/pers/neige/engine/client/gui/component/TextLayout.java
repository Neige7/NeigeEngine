package pers.neige.engine.client.gui.component;

import lombok.NonNull;

/** All positions are scaled GUI pixels and widths come from the sequences sent to the renderer. */
record TextLayout(@NonNull String align, boolean wrap, boolean clip, boolean button) {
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
