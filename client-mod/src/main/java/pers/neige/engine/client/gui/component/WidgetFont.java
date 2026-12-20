package pers.neige.engine.client.gui.component;

import java.util.Objects;
import java.util.function.Supplier;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.mixin.FontAccess;

/** Supply native widgets with one Font for drawing, hit testing, selection and scrolling. */
public final class WidgetFont implements Font.Provider, GlyphSource {
    private final @NonNull Font font = new Font(this);
    private final @NonNull Evaluator<String> fontId;
    private @Nullable String requested;
    private @NonNull FontDescription.Resource description = FontDescription.DEFAULT;
    private @Nullable GlyphSource previous, previousDefault;
    @Getter private int revision;

    public WidgetFont(@NonNull ScriptRuntime runtime, @NonNull Object value) {
        fontId = EvaluatorFactory.create(runtime, String.class, value);
    }

    public @NonNull Font resolve(@NonNull GuiComponentContext context, @Nullable GuiComponent owner) {
        Supplier<String> evaluate = () -> fontId.getOrDefault(context.evaluationContext(owner), "");
        val id = owner == null ? context.cachedValue("gui:title-font", evaluate) : context.cachedValue(owner, "font", evaluate);
        if (!Objects.equals(requested, id)) {
            requested = id;
            val parsed = ResourceText.parseId(id);
            description = parsed == null ? FontDescription.DEFAULT : new FontDescription.Resource(parsed);
        }
        val provider = vanilla();
        val current = provider.glyphs(description);
        val base = provider.glyphs(FontDescription.DEFAULT);
        if (current != previous || base != previousDefault) {
            previous = current;
            previousDefault = base;
            revision++;
        }
        return font;
    }

    // An edit may arrive between resource reload and the next draw. Never use an old glyph atlas.
    private static @NonNull Font.Provider vanilla() {
        return ((FontAccess) Minecraft.getInstance().font).neigeengine$provider();
    }

    @Override
    public @NonNull GlyphSource glyphs(@NonNull FontDescription requested) {
        return FontDescription.DEFAULT.equals(requested) ? this : vanilla().glyphs(requested);
    }

    @Override
    public @NonNull EffectGlyph effect() {
        return vanilla().effect();
    }

    @Override
    public @NonNull BakedGlyph getGlyph(int codePoint) {
        val provider = vanilla();
        val glyph = provider.glyphs(description).getGlyph(codePoint);
        return glyph.info() == SpecialGlyphs.MISSING ? provider.glyphs(FontDescription.DEFAULT).getGlyph(codePoint) : glyph;
    }

    @Override
    public @NonNull BakedGlyph getRandomGlyph(@NonNull RandomSource random, int codePoint) {
        return vanilla().glyphs(description).getRandomGlyph(random, codePoint);
    }
}
