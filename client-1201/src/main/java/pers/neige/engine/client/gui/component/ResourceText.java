package pers.neige.engine.client.gui.component;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntPredicate;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import net.minecraftforge.client.ForgeRenderTypes;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.gui.render.UiRenderContext;
import pers.neige.engine.client.mixin.FontAccess;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;
import pers.neige.engine.client.platform.ResourceLocations;

/**
 * Resource-pack font renderer with per-codepoint fallback and generic floating-point
 * {@code font-scale}, {@code shadow}, and {@code valign} overrides via {@code sections.ui-text}.
 */
final class ResourceText {
    private final @NonNull Evaluator<String> fontId;
    private final @NonNull TextLayout layout;
    private final boolean hasExplicitFont;
    private final float explicitScale;
    private @Nullable String requested, text;
    private @NonNull ResourceLocation description = Style.DEFAULT_FONT;
    private @Nullable FontSet source, base;
    private @NonNull List<FormattedCharSequence> lines = List.of();
    private @NonNull int[] widths = new int[0];
    private @Nullable GuiBounds bounds;
    private float lastScale = 1.0F;
    private boolean invalid;
    private int custom, fallback, layouts, frames, top, drawn;

    ResourceText(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, boolean button) {
        hasExplicitFont = object.has("font");
        fontId = EvaluatorFactory.create(runtime, String.class, GuiComponent.jsonValue(object, "font", "minecraft:default"));
        val align = GuiComponent.stringValue(object, "align", button ? "center" : "left").toLowerCase(Locale.ROOT);
        layout = new TextLayout(align, enabled(object, "wrap"), enabled(object, "clip"), button);
        explicitScale = parseFloat(GuiComponent.stringValue(object, "font-scale", "1.0"), 1.0F);
    }

    private static boolean enabled(@NonNull JsonObject object, @NonNull String key) {
        val value = GuiComponent.stringValue(object, key, "false");
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    void draw(@NonNull GuiComponentContext context, @NonNull GuiComponent owner, @NonNull GuiGraphicsExtractor graphics,
              @NonNull GuiBounds box, @NonNull String value, int color) {
        if (((color >>> 24) & 0xFF) <= 1) return;
        val font = context.fontRenderer();
        TextStyle styleSpec = resolveTextStyle(context, owner);
        val id = styleSpec.font != null && !styleSpec.font.isBlank()
            ? styleSpec.font
            : context.cachedValue(owner, "font", () -> fontId.getOrDefault(context.evaluationContext(owner), ""));
        if (!java.util.Objects.equals(requested, id)) {
            requested = id;
            val parsed = parseId(id);
            invalid = parsed == null;
            description = invalid ? Style.DEFAULT_FONT : parsed;
            text = null;
        }
        float scale = Math.max(0.25F, Math.min(4.0F, styleSpec.scale));
        val access = (FontAccess) font;
        val current = access.neigeengine$source(description);
        val defaultSource = access.neigeengine$source(Style.DEFAULT_FONT);
        int wrapBoxWidth = Math.max(1, Math.round(box.width() / scale));
        if (current != source || defaultSource != base || !value.equals(text)
            || bounds == null || Math.abs(lastScale - scale) > 0.001F
            || (layout.wrap() && bounds.width() != box.width())) {
            rebuild(font, current, defaultSource, value, wrapBoxWidth);
            lastScale = scale;
        }
        bounds = box;
        float lineStep = font.lineHeight * scale;
        float totalHeight = lines.size() * lineStep;
        float topF = resolveTop(box, totalHeight, styleSpec.valign);
        top = Math.round(topF);
        boolean clip = layout.clip();
        drawn = 0;
        if (clip && (box.width() <= 0 || box.height() <= 0)) return;
        if (clip) graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
        boolean useLinear = !invalid && !description.equals(Style.DEFAULT_FONT);
        boolean prevFilter = ForgeRenderTypes.enableTextTextureLinearFiltering;
        if (useLinear) {
            graphics.getGraphics().flush();
            ForgeRenderTypes.enableTextTextureLinearFiltering = true;
        }
        try {
            for (int i = 0; i < lines.size(); i++) {
                float y = topF + i * lineStep + styleSpec.dy;
                if (clip && y >= box.y() + box.height()) break;
                if (clip && y + lineStep <= box.y()) continue;
                float x = resolveOrigin(box, widths[i] * scale) + styleSpec.dx;
                if (Math.abs(scale - 1.0F) < 0.001F) {
                    graphics.text(font, lines.get(i), x, y, color, styleSpec.shadow);
                } else {
                    graphics.pose().pushMatrix();
                    try {
                        graphics.pose().translate(x, y);
                        graphics.pose().scale(scale, scale);
                        graphics.text(font, lines.get(i), 0.0F, 0.0F, color, styleSpec.shadow);
                    } finally {
                        graphics.pose().popMatrix();
                    }
                }
                drawn++;
            }
            if (useLinear) graphics.getGraphics().flush();
            frames++;
        } finally {
            if (useLinear) ForgeRenderTypes.enableTextTextureLinearFiltering = prevFilter;
            if (clip) graphics.disableScissor();
        }
    }

    private float resolveOrigin(@NonNull GuiBounds box, float scaledWidth) {
        if (box.width() <= 0) return box.x();
        return box.x() + switch (layout.align()) {
            case "center" -> (box.width() - scaledWidth) * 0.5F;
            case "right" -> box.width() - scaledWidth;
            default -> 0.0F;
        };
    }

    private float resolveTop(@NonNull GuiBounds box, float totalHeight, @NonNull String valign) {
        return switch (valign) {
            case "center", "middle" -> box.y() + (box.height() - totalHeight) * 0.5F;
            case "bottom" -> box.y() + box.height() - totalHeight;
            default -> box.y() + (layout.button() ? (box.height() - totalHeight) * 0.5F : 0.0F);
        };
    }

    @SuppressWarnings("unchecked")
    private @NonNull TextStyle resolveTextStyle(@NonNull GuiComponentContext context, @NonNull GuiComponent owner) {
        String font = null;
        float scale = explicitScale;
        boolean shadow = false;
        String valign = layout.button() ? "center" : "top";
        float dx = 0.0F, dy = 0.0F;
        if (context instanceof UiRenderContext renderCtx) {
            Map<String, Object> root = renderCtx.sectionMap("ui-text");
            if (root != null) {
                if (!hasExplicitFont && root.get("default-font") != null) {
                    font = String.valueOf(root.get("default-font")).trim();
                }
                if (root.get("default-scale") != null && Math.abs(scale - 1.0F) < 0.001F) {
                    scale = parseFloat(String.valueOf(root.get("default-scale")), scale);
                }
                if (root.get("default-shadow") != null) {
                    shadow = Boolean.parseBoolean(String.valueOf(root.get("default-shadow")));
                }
                Object entry = root.get(owner.id());
                if (entry instanceof Map<?, ?> m) {
                    Map<String, Object> spec = (Map<String, Object>) m;
                    if (spec.get("font") != null) font = String.valueOf(spec.get("font")).trim();
                    if (spec.get("font-scale") != null) scale = parseFloat(String.valueOf(spec.get("font-scale")), scale);
                    if (spec.get("scale") != null) scale = parseFloat(String.valueOf(spec.get("scale")), scale);
                    if (spec.get("shadow") != null) shadow = Boolean.parseBoolean(String.valueOf(spec.get("shadow")));
                    if (spec.get("valign") != null) valign = String.valueOf(spec.get("valign")).trim().toLowerCase(Locale.ROOT);
                    if (spec.get("dx") != null) dx = parseFloat(String.valueOf(spec.get("dx")), 0.0F);
                    if (spec.get("dy") != null) dy = parseFloat(String.valueOf(spec.get("dy")), 0.0F);
                }
            }
        }
        return new TextStyle(font, scale, shadow, valign, dx, dy);
    }

    private void rebuild(@NonNull Font font, @NonNull FontSet current, @NonNull FontSet defaultSource,
                         @NonNull String value, int width) {
        val styled = style(value, description, cp -> !invalid && (description.equals(Style.DEFAULT_FONT)
            || current.getGlyphInfo(cp, false) != SpecialGlyphs.MISSING));
        lines = font.split(styled.component, layout.limit(width));
        widths = new int[lines.size()];
        for (int i = 0; i < widths.length; i++) widths[i] = font.width(lines.get(i));
        source = current;
        base = defaultSource;
        text = value;
        custom = styled.custom;
        fallback = styled.fallback;
        layouts++;
    }

    static @Nullable ResourceLocation parseId(@Nullable String id) {
        if (id == null || id.isBlank() || "default".equals(id)) return Style.DEFAULT_FONT;
        if (id.contains("..") || id.endsWith(":")) return null;
        return ResourceLocations.tryParse(id.contains(":") ? id : "neigeengine:" + id);
    }

    record Styled(@NonNull Component component, int custom, int fallback) {}
    private record TextStyle(@Nullable String font, float scale, boolean shadow,
                             @NonNull String valign, float dx, float dy) {}

    /** Preserve vanilla formatting and select fallback per Unicode code point, never per UTF-16 char. */
    static @NonNull Styled style(@NonNull String text, @NonNull ResourceLocation font,
                                 @NonNull IntPredicate available) {
        val result = Component.empty();
        class Runs {
            final @NonNull StringBuilder buffer = new StringBuilder();
            @NonNull Style last = Style.EMPTY;
            int custom, fallback;

            void flush() {
                if (buffer.isEmpty()) return;
                result.append(Component.literal(buffer.toString()).setStyle(last));
                buffer.setLength(0);
            }

            boolean append(int index, @NonNull Style style, int cp) {
                if (cp != '\n' && cp != '\r') {
                    if (!available.test(cp)) fallback++;
                    else if (!font.equals(Style.DEFAULT_FONT)) {
                        style = style.withFont(font);
                        custom++;
                    }
                }
                if (!style.equals(last)) {
                    flush();
                    last = style;
                }
                buffer.appendCodePoint(cp);
                return true;
            }
        }
        val runs = new Runs();
        StringDecomposer.iterateFormatted(text, Style.EMPTY, runs::append);
        runs.flush();
        return new Styled(result, runs.custom, runs.fallback);
    }

    void appendState(@NonNull StringBuilder result) {
        if (bounds == null) return;
        val state = new JsonObject();
        state.addProperty("font", requested);
        state.addProperty("custom", custom);
        state.addProperty("fallback", fallback);
        state.addProperty("layouts", layouts);
        state.addProperty("frames", frames);
        state.addProperty("drawn", drawn);
        state.addProperty("x", bounds.x());
        state.addProperty("y", bounds.y());
        state.addProperty("top", top);
        val measured = new JsonArray();
        val origins = new JsonArray();
        for (int width : widths) {
            measured.add(width);
            origins.add(layout.origin(bounds, width));
        }
        state.add("widths", measured);
        state.add("origins", origins);
        result.append(",\"text-layout\":").append(state);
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
}
