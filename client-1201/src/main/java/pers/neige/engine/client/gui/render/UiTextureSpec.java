package pers.neige.engine.client.gui.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Locale;
import java.util.Map;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.gui.motion.UiMotionEngine;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;
import pers.neige.engine.client.platform.ResourceLocations;

/**
 * Generic declarative texture rendering helpers: ARGB tint/alpha blending,
 * directional UV progress clipping, radial pie texture clipping, and blend modes
 * ({@code normal}, {@code add}, {@code screen}). Contains zero domain-specific logic.
 */
public final class UiTextureSpec {
    private static final int RADIAL_SEGMENTS = 48;

    private UiTextureSpec() {
    }

    public static void drawConfiguredTexture(@NonNull GuiGraphicsExtractor graphics,
                                             @NonNull GuiComponentContext context,
                                             @NonNull String componentId,
                                             @NonNull ResourceLocation texture,
                                             @NonNull GuiBounds bounds,
                                             float componentAlpha) {
        Map<String, Object> config = resolveTextureConfig(context, componentId);
        float alpha = clamp01(componentAlpha);
        String blend = "normal";
        int tintRgb = 0xFFFFFF;
        String clipMode = "none";
        float progress = 1.0F;
        boolean hideWhenZero = false;
        float x = bounds.x();
        float y = bounds.y();
        float w = Math.max(0.0F, bounds.width());
        float h = Math.max(0.0F, bounds.height());

        if (config != null) {
            if (config.containsKey("show-if") && !evaluateShowIf(context, String.valueOf(config.get("show-if")))) {
                return;
            }
            alpha *= resolveScalar(context, config.get("alpha"), 1.0F);
            alpha = clamp01(alpha);
            if (config.containsKey("blend")) {
                blend = String.valueOf(config.get("blend")).trim().toLowerCase(Locale.ROOT);
            }
            if (config.containsKey("tint")) {
                tintRgb = parseRgb(config.get("tint"), 0xFFFFFF);
            }
            if (config.containsKey("clip")) {
                clipMode = String.valueOf(config.get("clip")).trim().toLowerCase(Locale.ROOT);
            }
            if (config.containsKey("progress")) {
                progress = clamp01(resolveScalar(context, config.get("progress"), 1.0F));
            }
            hideWhenZero = parseBool(config.get("hide-when-zero"), false);
            x += resolveScalar(context, config.get("dx"), 0.0F);
            y += resolveScalar(context, config.get("dy"), 0.0F);
            if (config.containsKey("exact-width")) w = Math.max(0.0F, resolveFloat(config.get("exact-width"), w));
            if (config.containsKey("exact-height")) h = Math.max(0.0F, resolveFloat(config.get("exact-height"), h));
        }

        if (alpha <= 0.004F || w <= 0.01F || h <= 0.01F) return;
        if (hideWhenZero && progress <= 0.001F) return;
        int argb = ((Math.round(alpha * 255.0F) & 0xFF) << 24) | (tintRgb & 0x00FFFFFF);

        switch (clipMode) {
            case "left", "horizontal" -> {
                if (progress <= 0.001F) return;
                blitTintedUv(graphics, texture, x, y, w * progress, h, 0.0F, 0.0F, progress, 1.0F, argb, blend);
            }
            case "right" -> {
                if (progress <= 0.001F) return;
                float u0 = 1.0F - progress;
                blitTintedUv(graphics, texture, x + w * u0, y, w * progress, h, u0, 0.0F, 1.0F, 1.0F, argb, blend);
            }
            case "bottom", "vertical-up" -> {
                if (progress <= 0.001F) return;
                float v0 = 1.0F - progress;
                blitTintedUv(graphics, texture, x, y + h * v0, w, h * progress, 0.0F, v0, 1.0F, 1.0F, argb, blend);
            }
            case "top", "vertical-down" -> {
                if (progress <= 0.001F) return;
                blitTintedUv(graphics, texture, x, y, w, h * progress, 0.0F, 0.0F, 1.0F, progress, argb, blend);
            }
            case "radial", "pie" -> {
                if (progress <= 0.002F) return;
                blitRadialPie(graphics, texture, x, y, w, h, progress, argb, blend);
            }
            default -> blitTintedUv(graphics, texture, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, argb, blend);
        }
    }

    /** Renders a tinted textured quad with floating-point coordinates, exact UV bounds, and blend mode. */
    public static void blitTintedUv(@NonNull GuiGraphicsExtractor graphics, @NonNull ResourceLocation texture,
                                    float x, float y, float w, float h,
                                    float u0, float v0, float u1, float v1,
                                    int argb, @NonNull String blendMode) {
        int a = (argb >>> 24) & 0xFF;
        if (a <= 0 || w <= 0.0F || h <= 0.0F || !isTextureReady(texture)) return;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        Matrix4f mat = graphics.getGraphics().pose().last().pose();
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        applyBlendMode(blendMode);
        try {
            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buf.vertex(mat, x, y + h, 0.0F).uv(u0, v1).color(r, g, b, a).endVertex();
            buf.vertex(mat, x + w, y + h, 0.0F).uv(u1, v1).color(r, g, b, a).endVertex();
            buf.vertex(mat, x + w, y, 0.0F).uv(u1, v0).color(r, g, b, a).endVertex();
            buf.vertex(mat, x, y, 0.0F).uv(u0, v0).color(r, g, b, a).endVertex();
            BufferUploader.drawWithShader(buf.end());
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    /** Renders a clockwise radial pie-clipped texture starting from 12 o'clock (-90 degrees). */
    public static void blitRadialPie(@NonNull GuiGraphicsExtractor graphics, @NonNull ResourceLocation texture,
                                     float x, float y, float w, float h,
                                     float ratio, int argb, @NonNull String blendMode) {
        float clamped = clamp01(ratio);
        if (clamped >= 0.999F) {
            blitTintedUv(graphics, texture, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, argb, blendMode);
            return;
        }
        int a = (argb >>> 24) & 0xFF;
        if (a <= 0 || clamped <= 0.002F || !isTextureReady(texture)) return;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float cx = x + w * 0.5F;
        float cy = y + h * 0.5F;
        float halfW = w * 0.5F;
        float halfH = h * 0.5F;
        int segs = Math.max(2, (int) Math.ceil(RADIAL_SEGMENTS * clamped));
        Matrix4f mat = graphics.getGraphics().pose().last().pose();
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        applyBlendMode(blendMode);
        try {
            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int i = 0; i < segs; i++) {
                double a0 = -Math.PI * 0.5 + (Math.PI * 2.0 * clamped * i) / segs;
                double a1 = -Math.PI * 0.5 + (Math.PI * 2.0 * clamped * (i + 1)) / segs;
                float[] p0 = squareEdgePoint(a0);
                float[] p1 = squareEdgePoint(a1);
                buf.vertex(mat, cx, cy, 0.0F).uv(0.5F, 0.5F).color(r, g, b, a).endVertex();
                buf.vertex(mat, cx + p1[0] * halfW, cy + p1[1] * halfH, 0.0F)
                    .uv(0.5F + p1[0] * 0.5F, 0.5F + p1[1] * 0.5F).color(r, g, b, a).endVertex();
                buf.vertex(mat, cx + p0[0] * halfW, cy + p0[1] * halfH, 0.0F)
                    .uv(0.5F + p0[0] * 0.5F, 0.5F + p0[1] * 0.5F).color(r, g, b, a).endVertex();
            }
            BufferUploader.drawWithShader(buf.end());
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    /** Intersects a ray from center at angle {@code rad} with the [-1, 1] square boundary. */
    private static float[] squareEdgePoint(double rad) {
        double dx = Math.cos(rad);
        double dy = Math.sin(rad);
        double scale = 1.0 / Math.max(Math.abs(dx), Math.abs(dy));
        return new float[]{(float) (dx * scale), (float) (dy * scale)};
    }

    private static boolean isTextureReady(@NonNull ResourceLocation texture) {
        if (!"neigeengine".equals(texture.getNamespace())) return true;
        if (texture.getPath().startsWith("media/runtime_")) return true;
        Minecraft client = Minecraft.getInstance();
        return client != null && client.getResourceManager() != null
            && client.getResourceManager().getResource(texture).isPresent();
    }

    private static void applyBlendMode(@NonNull String mode) {
        switch (mode) {
            case "add", "additive" -> RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            case "screen" -> RenderSystem.blendFunc(
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
            default -> RenderSystem.defaultBlendFunc();
        }
    }

    public static @Nullable ResourceLocation parseTextureId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.startsWith("local<->")) value = value.substring("local<->".length());
        if (value.contains("..") || value.contains("://")) return null;
        return ResourceLocations.tryParse(value.contains(":") ? value : "neigeengine:" + value);
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, Object> resolveTextureConfig(@NonNull GuiComponentContext context,
                                                                      @NonNull String componentId) {
        if (!(context instanceof UiRenderContext renderCtx)) return null;
        Map<String, Object> root = renderCtx.sectionMap("ui-texture");
        if (root == null) return null;
        Object entry = root.get(componentId);
        return entry instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    public static float resolveScalar(@NonNull GuiComponentContext context, @Nullable Object raw, float fallback) {
        if (raw == null) return fallback;
        if (raw instanceof Number n) return n.floatValue();
        String s = String.valueOf(raw).trim();
        if (s.isEmpty()) return fallback;
        if (s.startsWith("motion:") && context instanceof UiRenderContext renderCtx) {
            UiMotionEngine engine = renderCtx.motionEngine();
            if (engine != null) return engine.value(s.substring("motion:".length()), fallback);
        }
        if (s.startsWith("var:")) {
            String val = context.resolveClientValue(s.substring("var:".length()));
            return parseFloat(val, fallback);
        }
        return parseFloat(s, fallback);
    }

    private static float resolveFloat(@Nullable Object raw, float fallback) {
        if (raw instanceof Number n) return n.floatValue();
        return raw == null ? fallback : parseFloat(String.valueOf(raw), fallback);
    }

    private static float parseFloat(@Nullable String s, float fallback) {
        if (s == null || s.isBlank()) return fallback;
        try {
            float v = Float.parseFloat(s.trim());
            return Float.isFinite(v) ? v : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean parseBool(@Nullable Object raw, boolean fallback) {
        if (raw instanceof Boolean b) return b;
        if (raw == null) return fallback;
        String s = String.valueOf(raw).trim();
        if ("true".equalsIgnoreCase(s) || "1".equals(s)) return true;
        if ("false".equalsIgnoreCase(s) || "0".equals(s)) return false;
        return fallback;
    }

    private static int parseRgb(@Nullable Object raw, int fallback) {
        if (raw instanceof Number n) return n.intValue() & 0xFFFFFF;
        if (raw == null) return fallback;
        String s = String.valueOf(raw).trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        try {
            return (int) (Long.parseLong(s, 16) & 0xFFFFFFL);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    /** Evaluates simple declarative predicates like {@code motion:a > motion:b} or {@code var:flag == true}. */
    public static boolean evaluateShowIf(@NonNull GuiComponentContext context, @Nullable String expr) {
        if (expr == null || expr.isBlank()) return true;
        for (String clause : expr.split("&&")) {
            if (!evalClause(context, clause.trim())) return false;
        }
        return true;
    }

    private static boolean evalClause(@NonNull GuiComponentContext context, @NonNull String clause) {
        if (clause.isEmpty()) return true;
        String[] ops = {"!=", "==", ">=", "<=", ">", "<"};
        for (String op : ops) {
            int idx = clause.indexOf(op);
            if (idx <= 0) continue;
            String lhs = clause.substring(0, idx).trim();
            String rhs = clause.substring(idx + op.length()).trim();
            if ("==".equals(op) || "!=".equals(op)) {
                String lv = resolveTokenString(context, lhs);
                String rv = resolveTokenString(context, rhs);
                boolean eq = lv.equalsIgnoreCase(rv);
                return "==".equals(op) ? eq : !eq;
            }
            float lv = resolveScalar(context, lhs, 0.0F);
            float rv = resolveScalar(context, rhs, 0.0F);
            return switch (op) {
                case ">" -> lv > rv + 0.0005F;
                case "<" -> lv < rv - 0.0005F;
                case ">=" -> lv >= rv - 0.0005F;
                case "<=" -> lv <= rv + 0.0005F;
                default -> true;
            };
        }
        return "true".equalsIgnoreCase(resolveTokenString(context, clause));
    }

    private static @NonNull String resolveTokenString(@NonNull GuiComponentContext context, @NonNull String token) {
        if (token.startsWith("var:")) {
            String val = context.resolveClientValue(token.substring(4));
            return val == null ? "" : val.trim();
        }
        if (token.startsWith("motion:")) {
            return Float.toString(resolveScalar(context, token, 0.0F));
        }
        return token;
    }
}
