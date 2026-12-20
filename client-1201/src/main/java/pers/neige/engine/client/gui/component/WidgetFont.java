package pers.neige.engine.client.gui.component;

import java.util.Objects;
import java.util.function.Supplier;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.mixin.FontAccess;

/** Supply native widgets with one Font for drawing, hit testing, selection and scrolling. */
public final class WidgetFont extends FontSet {
    private final @NonNull Font font = new Font(id -> Style.DEFAULT_FONT.equals(id) ? this : source(id), false);
    private final @NonNull Evaluator<String> fontId;
    private @Nullable String requested;
    private @NonNull ResourceLocation description = Style.DEFAULT_FONT;
    private @Nullable FontSet previous, previousDefault;
    @Getter private int revision;

    public WidgetFont(@NonNull ScriptRuntime runtime, @NonNull Object value) {
        super(Minecraft.getInstance().getTextureManager(), Style.DEFAULT_FONT);
        fontId = EvaluatorFactory.create(runtime, String.class, value);
    }

    public @NonNull Font resolve(@NonNull GuiComponentContext context, @Nullable GuiComponent owner) {
        Supplier<String> evaluate = () -> fontId.getOrDefault(context.evaluationContext(owner), "");
        val id = owner == null ? context.cachedValue("gui:title-font", evaluate) : context.cachedValue(owner, "font", evaluate);
        if (!Objects.equals(requested, id)) {
            requested = id;
            val parsed = ResourceText.parseId(id);
            description = parsed == null ? Style.DEFAULT_FONT : parsed;
        }
        val current = source(description);
        val base = source(Style.DEFAULT_FONT);
        if (current != previous || base != previousDefault) {
            previous = current;
            previousDefault = base;
            revision++;
        }
        return font;
    }

    // An edit may arrive between resource reload and the next draw. Never use an old glyph atlas.
    private static @NonNull FontSet source(@NonNull ResourceLocation id) {
        return ((FontAccess) Minecraft.getInstance().font).neigeengine$source(id);
    }

    private @NonNull FontSet select(int codePoint) {
        val current = source(description);
        return current.getGlyphInfo(codePoint, false) == SpecialGlyphs.MISSING ? source(Style.DEFAULT_FONT) : current;
    }

    @Override public @NonNull GlyphInfo getGlyphInfo(int codePoint, boolean filter) {
        return select(codePoint).getGlyphInfo(codePoint, filter);
    }
    @Override public @NonNull BakedGlyph getGlyph(int codePoint) {
        return select(codePoint).getGlyph(codePoint);
    }
    @Override public @NonNull BakedGlyph getRandomGlyph(@NonNull GlyphInfo info) {
        return source(description).getRandomGlyph(info);
    }
    @Override public @NonNull BakedGlyph whiteGlyph() { return source(Style.DEFAULT_FONT).whiteGlyph(); }
}
