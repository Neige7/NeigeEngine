package pers.neige.engine.client.map;

import java.math.BigDecimal;
import java.math.RoundingMode;
import lombok.NonNull;
import pers.neige.engine.common.network.MapImage;

/** Shared projection for the normal HUD and the magnified alignment preview. */
record MapView(double centerX, double centerZ, double pixelsPerBlock) {
    static @NonNull MapView of(int blockX, int blockZ, int side, int zoom, int size) {
        return new MapView(blockX + .5, blockZ + .5, (double) size / (side * zoom));
    }

    double pixelX(double x) { return (x - centerX) * pixelsPerBlock; }
    double pixelY(double z) { return (z - centerZ) * pixelsPerBlock; }

    double drag(double origin, double pixels) {
        return Math.clamp(origin + pixels / pixelsPerBlock, -MapImage.LIMIT, MapImage.LIMIT);
    }

    static double coordinate(double original, double draft) {
        // Match the preview only on edited axes. Never round away an existing high-precision offset.
        return original == draft ? original : BigDecimal.valueOf(draft).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }
}
