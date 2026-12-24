package pers.neige.engine.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Inventory preview for a loaded, visible actor. The configured anchor is the floor at its feet. */
public final class SurfaceActor {
    private SurfaceActor() {}

    public static @Nullable AbstractClientPlayer player(String name) {
        var client = Minecraft.getInstance();
        var local = client.player;
        if (name == null || name.isEmpty() || local == null || client.level == null) return null;
        if (name.equalsIgnoreCase(local.getGameProfile().name())) return local;
        for (var candidate : client.level.players()) {
            if (candidate.getGameProfile().name().equalsIgnoreCase(name)
                    && !candidate.isInvisibleTo(local)) return candidate;
        }
        return null;
    }

    /** The inventory helper takes vertical offset BEFORE cursor X and Y. Never mutate the live entity. */
    public static void inventory(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1,
                                 int size, float offset, float lookX, float lookY, LivingEntity entity) {
        if (x1 <= x0 || y1 <= y0 || size <= 0 || !Float.isFinite(offset)
                || !Float.isFinite(lookX) || !Float.isFinite(lookY)) return;
        InventoryScreen.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, size, offset, lookX, lookY, entity);
    }

    public static boolean draw(GuiGraphicsExtractor g, PixelGrid grid, @Nullable PixelGrid.Rect clip,
                               double x, double y, double units, float lookX, float lookY,
                               @Nullable LivingEntity actor) {
        return draw(g, grid, clip, x, y, units, lookX, lookY, null, actor);
    }

    /** A screen-space focus is independent of the preview's clipping rectangle and floor. */
    public record Focus(float x, float y, float pitchFactor) {
        public Focus {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(pitchFactor)
                    || pitchFactor < 0 || pitchFactor > 1) throw new IllegalArgumentException("actor focus");
        }
        float cursorX(float center, float mouse) { return center + (mouse - x); }
        float cursorY(float center, float mouse) {
            if (pitchFactor == 1) return center + (mouse - y);
            double theta = Math.atan((mouse - y) / 40.0);
            return center + (float) (40 * Math.tan(theta * pitchFactor));
        }
    }

    public static boolean draw(GuiGraphicsExtractor g, PixelGrid grid, @Nullable PixelGrid.Rect clip,
            double x, double y, double units, float lookX, float lookY, @Nullable Focus focus,
            @Nullable LivingEntity actor) {
        if (actor == null || !Double.isFinite(x) || !Double.isFinite(y) ||
                !Double.isFinite(units) || units <= 0 || units > 1024) return false;
        float density = (float) (grid.step() * grid.sy());
        int size = Math.max(1, Math.round((float) units * density));
        int anchorX = Math.round(grid.x(x) * grid.sx());
        int anchorY = Math.round(grid.y(y) * grid.sy());
        int side = Math.ceilDiv(3 * size, 2);
        int left = anchorX - side, right = anchorX + side;
        int top = anchorY - (int) Math.ceil(size * 2.5), bottom = anchorY + Math.max(1, size / 4);
        var window = PixelClip.intersect(new PixelGrid.Rect(0, 0, grid.width(), grid.height()), clip);
        int x0 = Math.round(window.x() * grid.sx()), y0 = Math.round(window.y() * grid.sy());
        int x1 = Math.round(window.right() * grid.sx()), y1 = Math.round(window.bottom() * grid.sy());
        if (x0 >= x1 || y0 >= y1 || left >= x1 || right <= x0 || top >= y1 || bottom <= y0) return false;
        float offset = (anchorY - (top + bottom) / 2f) / size - actor.getBbHeight() / (2 * actor.getScale());
        var matrix = g.pose();
        matrix.pushMatrix();
        try {
            matrix.identity();
            g.enableScissor(x0, y0, x1, y1);
            try {
                if (focus != null) {
                    lookX = focus.cursorX((left + right) / 2f, lookX);
                    lookY = focus.cursorY((top + bottom) / 2f, lookY);
                }
                inventory(g, left, top, right, bottom, size, offset, lookX, lookY, actor);
            } finally {
                g.disableScissor();
            }
        } finally {
            matrix.popMatrix();
        }
        return true;
    }
}
