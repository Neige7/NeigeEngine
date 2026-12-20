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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.mixin.FontAccess;

/** Keep only the current layout. A pack reload supplies a new GlyphSource even if the font id is unchanged. */
final class ResourceText {
    private final @NonNull Evaluator<String> fontId;
    private final @NonNull TextLayout layout;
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
    }

    private static boolean enabled(@NonNull JsonObject object, @NonNull String key) {
        val value = GuiComponent.stringValue(object, key, "false");
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    void draw(@NonNull GuiComponentContext context, @NonNull GuiComponent owner, @NonNull GuiGraphicsExtractor graphics,
              @NonNull GuiBounds box, @NonNull String value, int color) {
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
        if (current != source || defaultSource != base || !value.equals(text)
            || bounds == null || layout.wrap() && bounds.width() != box.width()) {
            rebuild(font, current, defaultSource, value, box.width());
        }
        bounds = box;
        top = layout.top(box, lines.size() * font.lineHeight);
        boolean clip = layout.clip();
        drawn = 0;
        if (clip && (box.width() <= 0 || box.height() <= 0)) return;
        if (clip) graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
        try {
            for (int i = 0; i < lines.size(); i++) {
                int y = top + i * font.lineHeight;
                if (clip && y >= box.y() + box.height()) break;
                if (!layout.visible(box, y, font.lineHeight)) continue;
                graphics.text(font, lines.get(i), layout.origin(box, widths[i]), y, color);
                drawn++;
            }
            frames++;
        } finally {
            if (clip) graphics.disableScissor();
        }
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
}
