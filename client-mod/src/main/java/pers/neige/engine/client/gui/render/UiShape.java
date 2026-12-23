package pers.neige.engine.client.gui.render;

import lombok.NonNull;

/** Normalized quads in GUI winding order. A sector only needs a break at each crossed corner. */
record UiShape(float x, float y, float width, float height, float inner, double fraction) {
    @FunctionalInterface
    interface Vertex {
        void emit(float x, float y, float u, float v);
    }

    void draw(@NonNull Vertex out) {
        if (!(fraction > 0)) return;
        double progress = Math.min(fraction, 1);
        if (inner >= 0) {
            int count = (int) Math.ceil(progress * 48);
            float lastX = 0, lastY = -1;
            for (int i = 1; i <= count; i++) {
                double angle = Math.PI * 2 * Math.min(i / 48.0, progress);
                float nextX = (float) Math.sin(angle), nextY = -(float) Math.cos(angle);
                out.emit(x + width * lastX, y + width * lastY, 0, 0);
                out.emit(x + inner * lastX, y + inner * lastY, 0, 0);
                out.emit(x + inner * nextX, y + inner * nextY, 0, 0);
                out.emit(x + width * nextX, y + width * nextY, 0, 0);
                lastX = nextX;
                lastY = nextY;
            }
            return;
        }
        float u = 0.5F, v = 0;
        for (int i = 1; i <= 9; i += 2) {
            double end = Math.min(i / 8.0, progress);
            double angle = end * 2 * Math.PI;
            double dx = Math.sin(angle), dy = -Math.cos(angle);
            double scale = 0.5 / Math.max(Math.abs(dx), Math.abs(dy));
            float nextU = (float) (0.5 + dx * scale), nextV = (float) (0.5 + dy * scale);
            out.emit(x + width / 2, y + height / 2, 0.5F, 0.5F);
            out.emit(x + width * nextU, y + height * nextV, nextU, nextV);
            out.emit(x + width * u, y + height * v, u, v);
            out.emit(x + width * u, y + height * v, u, v);
            if (end >= progress) break;
            u = nextU;
            v = nextV;
        }
    }
}
