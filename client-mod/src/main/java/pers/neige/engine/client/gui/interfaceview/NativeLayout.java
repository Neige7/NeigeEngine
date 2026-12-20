package pers.neige.engine.client.gui.interfaceview;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.component.GuiBounds;

/** Integer partitioning keeps drawing and mouse hits on exactly the same scaled cells. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NativeLayout {
    static boolean fits(@Nullable GuiBounds box, int minWidth, int minHeight, int width, int height) {
        return box != null && box.width() >= minWidth && box.height() >= minHeight
            && box.x() >= 0 && box.y() >= 0 && box.x() <= width - box.width() && box.y() <= height - box.height();
    }

    static boolean overlaps(@NonNull GuiBounds a, @NonNull GuiBounds b) {
        return a.x() < b.x() + b.width() && b.x() < a.x() + a.width()
            && a.y() < b.y() + b.height() && b.y() < a.y() + a.height();
    }

    static boolean hit(@NonNull GuiBounds box, double x, double y) {
        return x >= box.x() && x < box.x() + box.width() && y >= box.y() && y < box.y() + box.height();
    }

    static @NonNull GuiBounds cell(@NonNull GuiBounds region, int slot, int rows) {
        int column = slot % 9, row = slot / 9;
        int x = column * region.width() / 9, y = row * region.height() / rows;
        return new GuiBounds(region.x() + x, region.y() + y, (column + 1) * region.width() / 9 - x,
            (row + 1) * region.height() / rows - y);
    }
}
