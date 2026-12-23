package pers.neige.engine.client.gui.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.client.ForgeRenderTypes;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;

/** Immediate Forge counterpart to the extracted NeoForge GUI states. */
public final class UiDraw {
    public static final boolean DEFAULT_SHADOW = false;
    private UiDraw() {}

    public static void hide(@NonNull Set<ResourceLocation> layers, @NonNull String key) {
        switch (key) {
            case "player_health", "health" -> layers.add(VanillaGuiOverlay.PLAYER_HEALTH.id());
            case "armor_level", "armor" -> layers.add(VanillaGuiOverlay.ARMOR_LEVEL.id());
            case "food_level", "food" -> layers.add(VanillaGuiOverlay.FOOD_LEVEL.id());
            case "air_level", "air" -> layers.add(VanillaGuiOverlay.AIR_LEVEL.id());
            case "experience_bar", "exp", "experience" -> layers.add(VanillaGuiOverlay.EXPERIENCE_BAR.id());
            case "hotbar" -> layers.add(VanillaGuiOverlay.HOTBAR.id());
            case "boss_event_progress", "boss" -> layers.add(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id());
            case "crosshair" -> layers.add(VanillaGuiOverlay.CROSSHAIR.id());
        }
    }

    public static void blit(@NonNull GuiGraphicsExtractor graphics, @NonNull ResourceLocation texture,
                            float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                            int color, @NonNull String blend) {
        draw(graphics, texture, color, blend, out -> {
            out.emit(x, y, u0, v0);
            out.emit(x, y + h, u0, v1);
            out.emit(x + w, y + h, u1, v1);
            out.emit(x + w, y, u1, v0);
        });
    }

    static void pie(@NonNull GuiGraphicsExtractor graphics, @NonNull ResourceLocation texture, float x, float y,
                    float w, float h, float ratio, int color, @NonNull String blend) {
        draw(graphics, texture, color, blend, new UiShape(x, y, w, h, -1, ratio)::draw);
    }

    public static void ring(@NonNull GuiGraphicsExtractor graphics, float x, float y, float inner, float outer,
                            double ratio, int color) {
        draw(graphics, null, color, "normal", new UiShape(x, y, outer, outer, inner, ratio)::draw);
    }

    private static void draw(@NonNull GuiGraphicsExtractor graphics, @Nullable ResourceLocation texture, int color,
                             @NonNull String blend, java.util.function.@NonNull Consumer<UiShape.Vertex> shape) {
        val matrix = graphics.getGraphics().pose().last().pose();
        if (texture == null) RenderSystem.setShader(GameRenderer::getPositionColorShader);
        else {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        RenderSystem.enableBlend();
        switch (blend) {
            case "add", "additive" -> RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            case "screen" -> RenderSystem.blendFunc(
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
            default -> RenderSystem.defaultBlendFunc();
        }
        try {
            val tess = Tesselator.getInstance();
            val buffer = tess.getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, texture == null
                ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR);
            shape.accept((x, y, u, v) -> {
                buffer.vertex(matrix, x, y, 0);
                if (texture != null) buffer.uv(u, v);
                buffer.color(color).endVertex();
            });
            tess.end();
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    public static void text(@NonNull GuiGraphicsExtractor graphics, @NonNull Font font,
                            @NonNull FormattedCharSequence line, int color, boolean shadow, boolean linear) {
        val gui = graphics.getGraphics();
        if (!linear) {
            gui.drawString(font, line, 0, 0, color, shadow);
            return;
        }
        gui.flush();
        boolean previous = ForgeRenderTypes.enableTextTextureLinearFiltering;
        try {
            ForgeRenderTypes.enableTextTextureLinearFiltering = true;
            gui.drawString(font, line, 0, 0, color, shadow);
            gui.flush();
        } finally {
            ForgeRenderTypes.enableTextTextureLinearFiltering = previous;
        }
    }
}
