package pers.neige.engine.client.gui.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

/** Extract immutable GUI states. All vertices are built later, on the render thread. */
public final class UiDraw {
    public static final boolean DEFAULT_SHADOW = true;
    private UiDraw() {}

    public static void hide(@NonNull Set<Identifier> layers, @NonNull String key) {
        switch (key) {
            case "player_health", "health" -> layers.add(VanillaGuiLayers.PLAYER_HEALTH);
            case "armor_level", "armor" -> layers.add(VanillaGuiLayers.ARMOR_LEVEL);
            case "food_level", "food" -> layers.add(VanillaGuiLayers.FOOD_LEVEL);
            case "air_level", "air" -> layers.add(VanillaGuiLayers.AIR_LEVEL);
            case "experience_bar", "exp", "experience" -> {
                layers.add(VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND);
                layers.add(VanillaGuiLayers.CONTEXTUAL_INFO_BAR);
                layers.add(VanillaGuiLayers.EXPERIENCE_LEVEL);
            }
            case "hotbar" -> layers.add(VanillaGuiLayers.HOTBAR);
            case "boss_event_progress", "boss" -> layers.add(VanillaGuiLayers.BOSS_OVERLAY);
            case "crosshair" -> layers.add(VanillaGuiLayers.CROSSHAIR);
        }
    }

    private static final RenderPipeline ADD = pipeline("add", BlendFactor.SRC_ALPHA, BlendFactor.ONE);
    private static final RenderPipeline SCREEN = pipeline("screen", BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_COLOR);

    private static @NonNull RenderPipeline pipeline(@NonNull String name, @NonNull BlendFactor source,
                                                     @NonNull BlendFactor destination) {
        return RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("neigeengine", "ui/" + name))
            .withColorTargetState(new ColorTargetState(new BlendFunction(source, destination,
                BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA))).build();
    }

    private static @NonNull RenderPipeline pipeline(@NonNull String blend) {
        return switch (blend) {
            case "add", "additive" -> ADD;
            case "screen" -> SCREEN;
            default -> RenderPipelines.GUI_TEXTURED;
        };
    }

    private static @NonNull TextureSetup texture(@NonNull Identifier id) {
        val texture = Minecraft.getInstance().getTextureManager().getTexture(id);
        return TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
    }

    public static void blit(@NonNull GuiGraphicsExtractor graphics, @NonNull Identifier id,
                            float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                            int color, @NonNull String blend) {
        val pose = new Matrix3x2f(graphics.pose()).translate(x, y).scale(w, h);
        graphics.submitGuiElementRenderState(new BlitRenderState(pipeline(blend), texture(id), pose,
            0, 0, 1, 1, u0, u1, v0, v1, color, graphics.peekScissorStack()));
    }

    static void pie(@NonNull GuiGraphicsExtractor graphics, @NonNull Identifier id, float x, float y,
                    float w, float h, float ratio, int color, @NonNull String blend) {
        submit(graphics, pipeline(blend), texture(id), new UiShape(x, y, w, h, -1, ratio), color,
            x, y, x + w, y + h);
    }

    public static void ring(@NonNull GuiGraphicsExtractor graphics, float x, float y, float inner, float outer,
                            double ratio, int color) {
        submit(graphics, RenderPipelines.GUI, TextureSetup.noTexture(), new UiShape(x, y, outer, outer, inner, ratio),
            color, x - outer, y - outer, x + outer, y + outer);
    }

    private static void submit(@NonNull GuiGraphicsExtractor graphics, @NonNull RenderPipeline pipeline,
                               @NonNull TextureSetup texture, @NonNull UiShape shape, int color,
                               float x, float y, float right, float bottom) {
        val pose = new Matrix3x2f(graphics.pose());
        val clip = graphics.peekScissorStack();
        val area = bounds(pose, clip, x, y, right, bottom);
        if (area != null) graphics.submitGuiElementRenderState(new ShapeState(pipeline, texture, pose, clip, area, shape, color));
    }

    private static @Nullable ScreenRectangle bounds(@NonNull Matrix3x2f pose, @Nullable ScreenRectangle clip,
                                                   float x, float y, float right, float bottom) {
        int l = (int) Math.floor(x), t = (int) Math.floor(y);
        val box = new ScreenRectangle(l, t, (int) Math.ceil(right) - l, (int) Math.ceil(bottom) - t).transformMaxBounds(pose);
        return clip == null ? box : box.intersection(clip);
    }

    private record ShapeState(@NonNull RenderPipeline pipeline, @NonNull TextureSetup textureSetup,
                              @NonNull Matrix3x2f pose, @Nullable ScreenRectangle scissorArea,
                              @NonNull ScreenRectangle bounds, @NonNull UiShape shape, int color) implements GuiElementRenderState {
        @Override public void buildVertices(@NonNull VertexConsumer sink) {
            shape.draw((x, y, u, v) -> {
                sink.addVertexWith2DPose(pose, x, y);
                if (shape.inner() < 0) sink.setUv(u, v);
                sink.setColor(color);
            });
        }
    }

    public static void text(@NonNull GuiGraphicsExtractor graphics, @NonNull Font font,
                            @NonNull FormattedCharSequence line, int color, boolean shadow, boolean linear) {
        if (!linear) {
            graphics.text(font, line, 0, 0, color, shadow);
            return;
        }
        val pose = new Matrix3x2f(graphics.pose());
        val clip = graphics.peekScissorStack();
        font.prepareText(line, 0, 0, color, shadow, false, 0).visit(new Font.GlyphVisitor() {
            @Override public void acceptRenderable(@NonNull TextRenderable glyph) {
                val area = bounds(pose, clip, glyph.left(), glyph.top(), glyph.right(), glyph.bottom());
                if (area == null) return;
                val state = new GlyphRenderState(pose, glyph, clip);
                boolean custom = glyph instanceof TextRenderable.Styled styled
                    && !FontDescription.DEFAULT.equals(styled.style().getFont());
                val setup = custom ? TextureSetup.singleTextureWithLightmap(glyph.textureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)) : state.textureSetup();
                graphics.submitGuiElementRenderState(new Glyph(state, area, setup));
            }
        });
    }

    private record Glyph(@NonNull GlyphRenderState state, @NonNull ScreenRectangle bounds,
                         @NonNull TextureSetup textureSetup) implements GuiElementRenderState {
        @Override public @NonNull RenderPipeline pipeline() { return state.pipeline(); }
        @Override public @Nullable ScreenRectangle scissorArea() { return state.scissorArea(); }
        @Override public void buildVertices(@NonNull VertexConsumer sink) { state.buildVertices(sink); }
    }
}
