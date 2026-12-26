package pers.neige.engine.client.effect.block;

/** A local selection bound. The pivot for vanilla head rotation is the centre of the cell. */
record SkullBounds(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    double getXsize() { return maxX - minX; }
    double getZsize() { return maxZ - minZ; }
    static SkullBounds rotated(SkullBounds outline, int steps) {
        double angle = -Math.PI * (steps & 15) / 8;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double dx = (outline.maxX + outline.minX - 1) * .5, dz = (outline.maxZ + outline.minZ - 1) * .5;
        double cx = .5 + cos * dx + sin * dz, cz = .5 - sin * dx + cos * dz;
        double w = (Math.abs(cos) * outline.getXsize() + Math.abs(sin) * outline.getZsize()) * .5;
        double d = (Math.abs(sin) * outline.getXsize() + Math.abs(cos) * outline.getZsize()) * .5;
        return new SkullBounds(cx - w, outline.minY, cz - d, cx + w, outline.maxY, cz + d);
    }
}
