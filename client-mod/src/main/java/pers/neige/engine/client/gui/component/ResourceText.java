package pers.neige.engine.client.gui.component;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;
import java.util.function.IntPredicate;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import pers.neige.engine.client.gui.render.UiDraw;
import pers.neige.engine.client.gui.render.UiRenderContext;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.mixin.FontAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Resource-pack font renderer with per-codepoint fallback and generic floating-point
 * {@code font-scale}, {@code shadow}, and {@code valign} overrides via {@code sections.ui-text}.
 */
final class ResourceText {
    private final @NonNull Evaluator<String> fontId;
    private final @NonNull TextLayout layout;
    private final float scale, dx, dy;
    private final boolean shadow;
    private final @NonNull String valign;
    private @Nullable String requested, text;
    private @NonNull FontDescription.Resource description = FontDescription.DEFAULT;
    private @Nullable GlyphSource source, base;
    private @NonNull List<FormattedCharSequence> lines = List.of();
    private @NonNull int[] widths = new int[0];
    private @Nullable GuiBounds bounds;
    private boolean invalid;
    private int custom, fallback, layouts, frames, top, drawn;

    ResourceText(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, boolean button) {
        fontId = EvaluatorFactory.create(runtime, String.class, GuiComponent.jsonValue(object, "font", "minecraft:default"));
        val align = GuiComponent.stringValue(object, "align", button ? "center" : "left").toLowerCase(Locale.ROOT);
        layout = new TextLayout(align, enabled(object, "wrap"), enabled(object, "clip"), button);
        scale = Math.max(0.25F, Math.min(4.0F, parseFloat(GuiComponent.stringValue(object, "font-scale", "1"), 1)));
        shadow = object.has("shadow") ? enabled(object, "shadow") : UiDraw.DEFAULT_SHADOW;
        valign = GuiComponent.stringValue(object, "valign", "").trim().toLowerCase(Locale.ROOT);
        dx = parseFloat(GuiComponent.stringValue(object, "dx", "0"), 0);
        dy = parseFloat(GuiComponent.stringValue(object, "dy", "0"), 0);
    }

    private static boolean enabled(@NonNull JsonObject object, @NonNull String key) {
        val value = GuiComponent.stringValue(object, key, "false");
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    void draw(@NonNull GuiComponentContext context, @NonNull GuiComponent owner, @NonNull GuiGraphicsExtractor graphics,
              @NonNull GuiBounds box, @NonNull String value, int color) {
        if (((color >>> 24) & 0xFF) <= 1) return;
        val font = context.fontRenderer();
        val id = context.cachedValue(owner, "font", () -> fontId.getOrDefault(context.evaluationContext(owner), ""));
        if (!java.util.Objects.equals(requested, id)) {
            requested = id;
            val parsed = parseId(id);
            invalid = parsed == null;
            description = invalid ? FontDescription.DEFAULT : new FontDescription.Resource(parsed);
            text = null;
        }
        val access = (FontAccess) font;
        val current = access.neigeengine$source(description);
        val defaultSource = access.neigeengine$source(FontDescription.DEFAULT);
        int wrapBoxWidth = Math.max(1, Math.round(box.width() / scale));
        if (current != source || defaultSource != base || !value.equals(text)
            || bounds == null
            || (layout.wrap() && bounds.width() != box.width())) {
            rebuild(font, current, defaultSource, value, wrapBoxWidth);
        }
        bounds = box;
        float lineStep = font.lineHeight * scale;
        float totalHeight = lines.size() * lineStep;
        float topF = resolveTop(box, totalHeight, valign) + dy;
        top = Math.round(topF);
        boolean clip = layout.clip();
        drawn = 0;
        if (clip && (box.width() <= 0 || box.height() <= 0)) return;
        if (clip) graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
        // Keep the exact vanilla glyph coverage for existing, unscaled text and fallback fonts.
        boolean useLinear = custom > 0 && (scale != 1 || context instanceof UiRenderContext ui && ui.stage() != null);
        try {
            for (int i = 0; i < lines.size(); i++) {
                float y = topF + i * lineStep;
                if (clip && y >= box.y() + box.height()) break;
                if (clip && y + lineStep <= box.y()) continue;
                float x = resolveOrigin(box, widths[i] * scale) + dx;
                if (!useLinear && scale == 1 && dx == 0 && dy == 0 && valign.isEmpty()
                    && shadow == UiDraw.DEFAULT_SHADOW) {
                    graphics.text(font, lines.get(i), (int) x, (int) y, color);
                    drawn++;
                    continue;
                }
                graphics.pose().pushMatrix();
                try {
                    graphics.pose().translate(x, y);
                    graphics.pose().scale(scale, scale);
                    UiDraw.text(graphics, font, lines.get(i), color, shadow, useLinear);
                } finally {
                    graphics.pose().popMatrix();
                }
                drawn++;
            }
            frames++;
        } finally {
            if (clip) graphics.disableScissor();
        }
    }

    private float resolveOrigin(@NonNull GuiBounds box, float scaledWidth) {
        if (scale == 1) return layout.origin(box, (int) scaledWidth);
        if (box.width() <= 0) return box.x();
        return box.x() + switch (layout.align()) {
            case "center" -> (box.width() - scaledWidth) * 0.5F;
            case "right" -> box.width() - scaledWidth;
            default -> 0.0F;
        };
    }

    private float resolveTop(@NonNull GuiBounds box, float totalHeight, @NonNull String valign) {
        if (scale == 1 && valign.isEmpty()) return layout.top(box, (int) totalHeight);
        return switch (valign) {
            case "top" -> box.y();
            case "center", "middle" -> box.y() + (box.height() - totalHeight) * 0.5F;
            case "bottom" -> box.y() + box.height() - totalHeight;
            default -> box.y() + (layout.button() ? (box.height() - totalHeight) * 0.5F : 0.0F);
        };
    }

    private void rebuild(@NonNull Font font, @NonNull GlyphSource current, @NonNull GlyphSource defaultSource,
                         @NonNull String value, int width) {
        val styled = style(value, description, cp -> !invalid && (description.equals(FontDescription.DEFAULT)
            || current.getGlyph(cp).info() != SpecialGlyphs.MISSING));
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

    static @Nullable Identifier parseId(@Nullable String id) {
        if (id == null || id.isBlank() || "default".equals(id)) return FontDescription.DEFAULT.id();
        if (id.contains("..") || id.endsWith(":")) return null;
        return Identifier.tryParse(id.contains(":") ? id : "neigeengine:" + id);
    }

    record Styled(@NonNull Component component, int custom, int fallback) {}

    /** Preserve vanilla formatting and select fallback per Unicode code point, never per UTF-16 char. */
    static @NonNull Styled style(@NonNull String text, @NonNull FontDescription.Resource font,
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
                    else if (!font.equals(FontDescription.DEFAULT)) {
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
        state.addProperty("scale", scale);
        state.addProperty("shadow", shadow);
        val measured = new JsonArray();
        val origins = new JsonArray();
        for (int width : widths) {
            measured.add(Math.round(width * scale));
            origins.add(Math.round(resolveOrigin(bounds, width * scale) + dx));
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
