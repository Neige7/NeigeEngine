package pers.neige.engine.client.map;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import pers.neige.engine.common.network.MapImage;

/** A private draft over the live surface. Only the Save button sends offsets. */
final class MapAlignmentScreen extends Screen {
    private final @NonNull MapHud map;
    private final @NonNull MapImage original;
    private final @NonNull MapTexture texture;
    private final @NonNull String editor;
    private int left, top, side, panel, row, frames;
    private int opacity = 55, magnify = 1;
    private double x, z;
    private boolean draggingImage, draggingSlider;

    MapAlignmentScreen(@NonNull MapHud map, @NonNull MapImage image, @NonNull MapTexture texture,
                       @NonNull String editor) {
        super(Component.literal("图片地图校准"));
        this.map = map;
        original = image;
        this.texture = texture;
        this.editor = editor;
        x = image.x();
        z = image.z();
    }

    @Override protected void init() {
        side = Math.max(32, Math.min(width - 156, height - 28)) & ~1;
        left = (width - side - 132) / 2;
        top = (height - side) / 2;
        panel = left + side + 12;
        row = (height - 184) / 2;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        if (!map.editing(editor)) super.onClose();
    }

    @Override public void onClose() {
        map.reply(editor, false, x, z);
        super.onClose();
    }

    @Override public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        if (!map.editing(editor)) return;
        int y = Math.min(top, row);
        g.fill(0, 0, width, height, 0xb80b1017);
        g.fill(left - 7, y - 7, panel + 127, height - y + 7, 0xff152332);
        g.fill(left - 1, top - 1, left + side + 1, top + side + 1, 0xff6e91a2);
        g.fill(left, top, left + side, top + side, 0xff233240);
        map.drawMap(g, left, top, side, magnify, x, z, Math.round(opacity * 2.55f));
        int cx = left + side / 2, cy = top + side / 2;
        g.fill(cx - 4, cy, cx + 5, cy + 1, 0xffb5faff);
        g.fill(cx, cy - 4, cx + 1, cy + 5, 0xffb5faff);
        g.text(font, "N", cx - 3, top + 4, 0xffffffff);
        g.text(font, "图片地图校准", panel, row + 2, 0xff88e5d0);
        g.text(font, "拖动图片，滚轮缩放", panel, row + 17, 0xffb3c6d8);
        g.text(font, String.format(Locale.ROOT, "X  %.3f", x), panel, row + 35, 0xffffffff);
        g.text(font, String.format(Locale.ROOT, "Z  %.3f", z), panel, row + 47, 0xffffffff);
        g.text(font, "图片透明度  " + (100 - opacity) + "%", panel, row + 65, 0xffb3c6d8);
        int thumb = panel + Math.round((100 - opacity) * 1.2f);
        g.fill(panel, row + 83, panel + 120, row + 86, 0xff41586b);
        g.fill(panel, row + 83, thumb, row + 86, 0xff62cfb7);
        g.fill(thumb - 2, row + 79, thumb + 2, row + 90, 0xffe7fffb);
        button(g, 0, 98, 28, "-", mx, my, false);
        g.text(font, "×" + magnify, panel + 53, row + 104, 0xffffffff);
        button(g, 92, 98, 28, "+", mx, my, false);
        button(g, 0, 122, 57, "图片居中", mx, my, false);
        button(g, 63, 122, 57, "重置", mx, my, false);
        button(g, 0, 162, 57, "取消", mx, my, false);
        button(g, 63, 162, 57, "保存", mx, my, true);
        frames++;
    }

    private void button(@NonNull GuiGraphicsExtractor g, int dx, int dy, int w, @NonNull String label,
                        int mx, int my, boolean primary) {
        int l = panel + dx, t = row + dy;
        boolean hover = mx >= l && mx < l + w && my >= t && my < t + 20;
        g.fill(l, t, l + w, t + 20, primary ? (hover ? 0xff42ac97 : 0xff207f72) : (hover ? 0xff45667e : 0xff2b4155));
        g.text(font, label, l + (w - font.width(label)) / 2, t + 6, 0xffffffff);
    }

    private void slide(double position) {
        opacity = 100 - Math.clamp(Math.round((position - panel) / 1.2), 0, 100);
    }

    @Override public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean twice) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !map.editing(editor)) return false;
        val u = event.x() - panel;
        val v = event.y() - row;
        if (event.x() >= left && event.x() < left + side && event.y() >= top && event.y() < top + side) {
            draggingImage = true;
            return true;
        }
        if (u < 0 || u > 120) return false;
        if (v >= 76 && v < 94) {
            draggingSlider = true;
            slide(event.x());
        } else if (v >= 98 && v < 118 && (u < 28 || u >= 92)) {
            zoom(u >= 92);
        } else if (v >= 122 && v < 142 && (u < 57 || u >= 63)) {
            val view = map.view(side);
            x = u < 57 ? clamp(view.centerX() - texture.width * original.blocksPerPixel() / 2) : original.x();
            z = u < 57 ? clamp(view.centerZ() - texture.height * original.blocksPerPixel() / 2) : original.z();
        } else if (v >= 162 && v < 182 && (u < 57 || u >= 63)) {
            if (u < 57) onClose();
            else {
                map.reply(editor, true, MapView.coordinate(original.x(), x), MapView.coordinate(original.z(), z));
                super.onClose();
            }
        } else return false;
        return true;
    }

    private static double clamp(double offset) {
        return Math.clamp(offset, -MapImage.LIMIT, MapImage.LIMIT);
    }

    @Override public boolean mouseDragged(@NonNull MouseButtonEvent event, double dx, double dy) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !map.editing(editor)) return false;
        if (draggingSlider) slide(event.x());
        else if (draggingImage) {
            val view = map.view(side * magnify);
            x = view.drag(x, dx);
            z = view.drag(z, dy);
        } else return false;
        return true;
    }

    @Override public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        draggingSlider = draggingImage = false;
        return true;
    }

    private void zoom(boolean in) {
        magnify = in ? Math.min(8, magnify * 2) : Math.max(1, magnify / 2);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (dy == 0) return false;
        zoom(dy > 0);
        return true;
    }

    @NonNull JsonObject state() {
        val data = new JsonObject();
        data.addProperty("left", left);
        data.addProperty("top", top);
        data.addProperty("size", side);
        data.addProperty("panel", panel);
        data.addProperty("row", row);
        data.addProperty("frames", frames);
        data.addProperty("opacity", opacity);
        data.addProperty("magnify", magnify);
        data.addProperty("offset-x", MapView.coordinate(original.x(), x));
        data.addProperty("offset-z", MapView.coordinate(original.z(), z));
        return data;
    }
}
