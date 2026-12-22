package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import lombok.NonNull;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.GuiComponentTransform;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.gui.component.UiSlotStyle;
import pers.neige.engine.client.gui.motion.UiMotionEngine;
import pers.neige.engine.client.gui.render.UiRenderContext;
import pers.neige.engine.client.gui.render.UiTextureSpec;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;

/**
 * Slot component with optional declarative transparent-frame styling.
 * Default mode preserves the standard framed slot rendering.
 * When opted in via {@code ne-slot-frame: "transparent"} and optional {@code sections.ui-slots},
 * selects empty/filled slot textures from the live {@link ItemStack}, smoothly fades in the focus
 * overlay on hover via {@link UiMotionEngine}, and supports selected-slot highlights and read-only
 * {@code player_held} item previews.
 */
public final class SlotComponent extends GuiComponent {
    public SlotComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        boolean transparent = "transparent".equalsIgnoreCase(context.resolveClientValue("ne-slot-frame"));
        if (!transparent) {
            graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(),
                0xFF202020);
            graphics.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 0xFFB0B0B0);
            context.drawItem(graphics, bounds, context.slotItem(this), context.slotCount(this));
            return;
        }

        UiRenderContext renderCtx = context instanceof UiRenderContext rc ? rc : null;
        UiSlotStyle style = renderCtx == null ? null : renderCtx.slotStyle();
        UiMotionEngine motion = renderCtx == null ? null : renderCtx.motionEngine();
        GuiComponentTransform transform = context.componentTransform(id());
        float baseAlpha = transform == null ? 1.0F : Math.max(0.0F, Math.min(1.0F, transform.alpha()));
        if (baseAlpha <= 0.004F) return;

        String ident = identifier(context);
        if ("player_held".equalsIgnoreCase(ident)) {
            ItemStack held = renderCtx == null ? null : renderCtx.resolveHeldSlotItem();
            if (held != null && !held.isEmpty()) {
                drawScaledItem(graphics, context.fontRenderer(), bounds, held, itemSize(context), false);
            }
            return;
        }

        ItemStack realStack = renderCtx == null ? null : renderCtx.resolveSlotItem(this);
        boolean filled = realStack != null && !realStack.isEmpty();

        if (style != null) {
            ResourceLocation tile = filled ? style.filledTextureFor(id()) : style.emptyTextureFor(id());
            if (tile != null) {
                blitFull(graphics, tile, bounds, baseAlpha);
            }
            if (isSelectedHotbarSlot(context, style, ident) && style.getSelectedTexture() != null) {
                blitFull(graphics, style.getSelectedTexture(), bounds, baseAlpha);
            }
        }

        if (filled) {
            drawScaledItem(graphics, context.fontRenderer(), bounds, realStack, itemSize(context), true);
        } else {
            String emptyPath = path(context);
            if (emptyPath != null && !emptyPath.isBlank()) {
                context.drawTexture(graphics, this,
                    new GuiBounds(bounds.x() + 1, bounds.y() + 1,
                        Math.max(1, bounds.width() - 2), Math.max(1, bounds.height() - 2)),
                    emptyPath);
            }
            if (realStack == null) {
                context.drawItem(graphics, bounds, context.slotItem(this), context.slotCount(this));
            }
        }

        boolean hovered = interact(context) && context.isHovered(this, mouseX, mouseY);
        long focusMs = style == null ? 110L : style.getFocusDurationMs();
        float focusAlpha = motion != null ? motion.hoverProgress(id(), hovered, focusMs) : (hovered ? 1.0F : 0.0F);
        if (focusAlpha > 0.004F) {
            ResourceLocation focusTex = style == null ? null : style.getFocusTexture();
            if (focusTex != null) {
                blitFull(graphics, focusTex, bounds, focusAlpha * baseAlpha);
            } else {
                int fillA = Math.round(0x22 * focusAlpha * baseAlpha);
                int edgeA = Math.round(0xC0 * focusAlpha * baseAlpha);
                graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(),
                    (fillA << 24) | 0xFFD184);
                graphics.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                    (edgeA << 24) | 0xFFC361);
            }
        }
    }

    private static boolean isSelectedHotbarSlot(@NonNull GuiComponentContext context,
                                                @NonNull UiSlotStyle style,
                                                @Nullable String ident) {
        if (ident == null || !ident.startsWith("player_") || style.getSelectedVar().isEmpty()) return false;
        String suffix = ident.substring("player_".length());
        if (suffix.length() != 1 || suffix.charAt(0) < '0' || suffix.charAt(0) > '8') return false;
        String current = context.resolveClientValue(style.getSelectedVar());
        return suffix.equals(current == null ? "" : current.trim());
    }

    private static void blitFull(@NonNull GuiGraphicsExtractor graphics, @NonNull ResourceLocation texture,
                                 @NonNull GuiBounds bounds, float alpha) {
        int argb = ((Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) & 0xFF) << 24) | 0xFFFFFF;
        UiTextureSpec.blitTintedUv(graphics, texture, bounds.x(), bounds.y(),
            Math.max(1, bounds.width()), Math.max(1, bounds.height()), 0.0F, 0.0F, 1.0F, 1.0F, argb, "normal");
    }

    private static void drawScaledItem(@NonNull GuiGraphicsExtractor graphics, @NonNull Font font,
                                       @NonNull GuiBounds bounds, @NonNull ItemStack stack,
                                       int targetSize, boolean drawDecorations) {
        float desired = targetSize > 0 ? Math.min(bounds.width(), targetSize)
            : Math.min(bounds.width(), bounds.height()) * 0.77F;
        float scale = Math.max(0.5F, desired / 16.0F);
        float x = bounds.x() + (bounds.width() - 16.0F * scale) * 0.5F;
        float y = bounds.y() + (bounds.height() - 16.0F * scale) * 0.5F;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y);
            graphics.pose().scale(scale, scale);
            graphics.item(stack, 0, 0);
            if (drawDecorations) graphics.itemDecorations(font, stack, 0, 0);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
