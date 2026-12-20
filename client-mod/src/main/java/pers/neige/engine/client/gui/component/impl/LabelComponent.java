package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.text.StringSearcher;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class LabelComponent extends GuiComponent {
    public LabelComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        val value = text(context);
        val replacements = imageReplacements(context);
        if (replacements.isEmpty()) {
            int tint = context.applyAlpha(this, opaque(color(context)));
            if (!drawText(context, graphics, bounds, value, tint)) {
                graphics.text(context.fontRenderer(), value, bounds.x(), bounds.y(), tint);
            }
            return;
        }
        val font = getWidgetFont() == null ? context.fontRenderer() : getWidgetFont().resolve(context, this);
        val builder = StringSearcher.builder().ignoreOverlaps();
        replacements.keySet().forEach(builder::addSearchString);
        val searcher = builder.build();
        var y = bounds.y();
        for (String line : value.split("\\n", -1)) {
            var x = bounds.x();
            val tokens = searcher.tokenize(line);
            for (StringSearcher.Token token : tokens) {
                if (!token.match()) {
                    graphics.text(font, token.fragment(), x, y,
                        context.applyAlpha(this, opaque(color(context))));
                    x += font.width(token.fragment());
                    continue;
                }
                val replacement = imageReplacement(replacements.get(token.fragment()),
                    context.fontRenderer().lineHeight);
                int imageY = y + Math.max(0, context.fontRenderer().lineHeight - replacement.height()) / 2;
                context.drawTexture(graphics, this,
                    new GuiBounds(x, imageY, replacement.width(), replacement.height()), replacement.path());
                x += replacement.width();
            }
            y += context.fontRenderer().lineHeight;
        }
    }

    protected static int opaque(int color) {
        return color | 0xFF000000;
    }

    private @NonNull ImageReplacement imageReplacement(@NonNull Object value, int defaultSize) {
        if (value instanceof Map<?, ?> map) {
            val rawPath = map.containsKey("path") ? map.get("path") : "";
            val path = String.valueOf(rawPath);
            val width = integer(map.get("width"), defaultSize);
            val height = integer(map.get("height"), defaultSize);
            return new ImageReplacement(path, Math.max(1, width), Math.max(1, height));
        }
        return new ImageReplacement(String.valueOf(value), defaultSize, defaultSize);
    }

    private int integer(@Nullable Object value, int fallback) {
        if (value instanceof Number number) return number.intValue();
        try {
            return value == null ? fallback : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private record ImageReplacement(String path, int width, int height) {
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
