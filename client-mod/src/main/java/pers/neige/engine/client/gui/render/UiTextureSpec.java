package pers.neige.engine.client.gui.render;

import java.util.Locale;
import java.util.Map;
import lombok.NonNull;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.gui.motion.UiMotionEngine;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Generic declarative texture rendering helpers: ARGB tint/alpha blending,
 * directional UV progress clipping, radial pie texture clipping, and blend modes
 * ({@code normal}, {@code add}, {@code screen}). Contains zero domain-specific logic.
 */
public final class UiTextureSpec {
    private UiTextureSpec() {
    }

    public static void drawConfiguredTexture(@NonNull GuiGraphicsExtractor graphics,
                                             @NonNull GuiComponentContext context,
                                             @NonNull String componentId,
                                             @NonNull Identifier texture,
                                             @NonNull GuiBounds bounds,
                                             float componentAlpha) {
        Map<String, Object> config = resolveTextureConfig(context, componentId);
        if (config == null && componentAlpha == 1F) {
            GuiComponentContext.blitTexture(graphics, texture, bounds);
            return;
        }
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
        if ("screen".equals(blend) && alpha < 1) {
            tintRgb = Math.round((tintRgb >> 16 & 255) * alpha) << 16
                | Math.round((tintRgb >> 8 & 255) * alpha) << 8 | Math.round((tintRgb & 255) * alpha);
        }
        int argb = Math.round(alpha * 255.0F) << 24 | (tintRgb & 0x00FFFFFF);

        switch (clipMode) {
            case "left", "horizontal" -> {
                if (progress <= 0.001F) return;
                UiDraw.blit(graphics, texture, x, y, w * progress, h, 0.0F, 0.0F, progress, 1.0F, argb, blend);
            }
            case "right" -> {
                if (progress <= 0.001F) return;
                float u0 = 1.0F - progress;
                UiDraw.blit(graphics, texture, x + w * u0, y, w * progress, h, u0, 0.0F, 1.0F, 1.0F, argb, blend);
            }
            case "bottom", "vertical-up" -> {
                if (progress <= 0.001F) return;
                float v0 = 1.0F - progress;
                UiDraw.blit(graphics, texture, x, y + h * v0, w, h * progress, 0.0F, v0, 1.0F, 1.0F, argb, blend);
            }
            case "top", "vertical-down" -> {
                if (progress <= 0.001F) return;
                UiDraw.blit(graphics, texture, x, y, w, h * progress, 0.0F, 0.0F, 1.0F, progress, argb, blend);
            }
            case "radial", "pie" -> {
                if (progress <= 0.002F) return;
                UiDraw.pie(graphics, texture, x, y, w, h, progress, argb, blend);
            }
            default -> UiDraw.blit(graphics, texture, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, argb, blend);
        }
    }

    public static @Nullable Identifier parseTextureId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.startsWith("local<->")) value = value.substring("local<->".length());
        if (value.contains("..") || value.contains("://")) return null;
        return Identifier.tryParse(value.contains(":") ? value : "neigeengine:" + value);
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
        if (raw instanceof Number n) return Float.isFinite(n.floatValue()) ? n.floatValue() : fallback;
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
        if (raw instanceof Number n) return Float.isFinite(n.floatValue()) ? n.floatValue() : fallback;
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
                boolean eq = lv.equalsIgnoreCase(rv) || ((lhs.startsWith("motion:") || rhs.startsWith("motion:"))
                    && Math.abs(parseFloat(lv, Float.NaN) - parseFloat(rv, Float.NaN)) <= 0.0005F);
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
        if (clause.startsWith("motion:")) return resolveScalar(context, clause, 0) != 0;
        return parseBool(resolveTokenString(context, clause), false);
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
