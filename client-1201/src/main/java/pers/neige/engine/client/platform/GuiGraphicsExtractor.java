package pers.neige.engine.client.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Adapt the shared GUI drawing operations to the immediate Forge renderer. */
@RequiredArgsConstructor
public final class GuiGraphicsExtractor {
    @Getter private final @NonNull GuiGraphics graphics;

    public static void entity(@NonNull GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int scale,
                              float mouseX, float mouseY, float offset, net.minecraft.world.entity.@NonNull LivingEntity entity) {
        int center = (x + right) / 2;
        graphics.enableScissor(x, y, right, bottom);
        try {
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(
                graphics.getGraphics(), center, (int) ((y + bottom + entity.getBbHeight() * scale) / 2),
                scale, center - mouseX, (y + bottom) * .5f - mouseY, entity);
        } finally {
            graphics.disableScissor();
        }
    }

    public int guiWidth() { return graphics.guiWidth(); }
    public int guiHeight() { return graphics.guiHeight(); }
    public @NonNull GuiGraphicsExtractor pose() { return this; }
    public void pushMatrix() { graphics.pose().pushPose(); }
    public void popMatrix() { graphics.pose().popPose(); }
    public void translate(double x, double y) { graphics.pose().translate(x, y, 0); }
    public void rotate(float radians) { graphics.pose().mulPose(Axis.ZP.rotation(radians)); }
    public void scale(float x, float y) { graphics.pose().scale(x, y, 1); }
    public void enableScissor(int l, int t, int r, int b) { graphics.enableScissor(l, t, r, b); }
    public void disableScissor() { graphics.disableScissor(); }
    public void fill(int x, int y, int r, int b, int color) { graphics.fill(x, y, r, b, color); }
    public void outline(int x, int y, int w, int h, int color) { graphics.renderOutline(x, y, w, h, color); }

    public void fillGradient(int x, int y, int r, int b, int top, int bottom) {
        graphics.fillGradient(x, y, r, b, top, bottom);
    }

    public void text(@NonNull Font font, @NonNull String text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void text(@NonNull Font font, @NonNull Component text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void text(@NonNull Font font, @NonNull FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void centeredText(@NonNull Font font, @NonNull String text, int x, int y, int color) {
        graphics.drawCenteredString(font, text, x, y, color);
    }

    public void centeredText(@NonNull Font font, @NonNull Component text, int x, int y, int color) {
        graphics.drawCenteredString(font, text, x, y, color);
    }

    public void item(@NonNull ItemStack stack, int x, int y) { graphics.renderItem(stack, x, y); }
    public void itemDecorations(@NonNull Font font, @NonNull ItemStack stack, int x, int y) {
        graphics.renderItemDecorations(font, stack, x, y);
    }

    public void setTooltipForNextFrame(@NonNull Font font, @NonNull ItemStack stack, int x, int y) {
        graphics.renderTooltip(font, stack, x, y);
    }

    public void blit(@NonNull ResourceLocation texture, int l, int t, int r, int b,
                     float u0, float u1, float v0, float v1) {
        blit(texture, l, t, u0 * 4096, v0 * 4096, r - l, b - t,
            Math.round((u1 - u0) * 4096), Math.round((v1 - v0) * 4096), 4096, 4096, -1);
    }

    public void blit(@NonNull ResourceLocation texture, int x, int y, float u, float v,
                     int w, int h, int sw, int sh, int tw, int th) {
        blit(texture, x, y, u, v, w, h, sw, sh, tw, th, -1);
    }

    public void blit(@NonNull ResourceLocation texture, int x, int y, float u, float v,
                     int w, int h, int sw, int sh, int tw, int th, int color) {
        val old = RenderSystem.getShaderColor();
        float red = old[0], green = old[1], blue = old[2], alpha = old[3];
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f,
            (color & 255) / 255f, (color >>> 24) / 255f);
        try {
            graphics.blit(texture, x, y, w, h, u, v, sw, sh, tw, th);
        } finally {
            graphics.setColor(red, green, blue, alpha);
            RenderSystem.disableBlend();
        }
    }
}
