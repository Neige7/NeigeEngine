package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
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
    private final boolean styleImages;
    private @Nullable String lastText;
    private @NonNull String[] lines = new String[0];

    public LabelComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
        // Old ui-text defaults never altered inline image positioning.
        styleImages = Boolean.parseBoolean(stringValue(object, "fit-width", "false"))
            || object.has("shadow") && !object.has("ui-text");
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
                val font = context.fontRenderer();
                if (value.indexOf('\n') < 0) {
                    graphics.text(font, value, bounds.x(), bounds.y(), tint);
                    return;
                }
                int y = bounds.y();
                for (val line : lines(value)) {
                    graphics.text(font, line, bounds.x(), y, tint);
                    y += font.lineHeight;
                }
            }
            return;
        }
        val font = getWidgetFont() == null ? context.fontRenderer() : getWidgetFont().resolve(context, this);
        val builder = StringSearcher.builder().ignoreOverlaps();
        replacements.keySet().forEach(builder::addSearchString);
        val searcher = builder.build();
        int tint = context.applyAlpha(this, opaque(color(context)));
        val rows = new ArrayList<List<Run>>();
        for (String line : lines(value)) {
            val row = new ArrayList<Run>();
            for (val token : searcher.tokenize(line)) {
                val image = token.match() ? imageReplacement(replacements.get(token.fragment()), font.lineHeight) : null;
                row.add(new Run(token.fragment(), image, image == null ? font.width(token.fragment()) : image.width()));
            }
            rows.add(row);
        }
        if (styleImages) {
            int[] widths = new int[rows.size()];
            for (int i = 0; i < rows.size(); i++) {
                long width = 0;
                for (val run : rows.get(i)) width += run.width();
                widths[i] = (int) Math.min(Integer.MAX_VALUE, width);
            }
            drawInlineLines(graphics, bounds, font, widths, (i, shadow) ->
                drawRow(context, graphics, font, rows.get(i), 0, 0, tint, shadow));
        } else {
            int y = bounds.y();
            for (val row : rows) {
                drawRow(context, graphics, font, row, bounds.x(), y, tint, null);
                y += font.lineHeight;
            }
        }
    }

    private @NonNull String[] lines(@NonNull String value) {
        if (!value.equals(lastText)) {
            lines = value.split("\n", -1);
            lastText = value;
        }
        return lines;
    }

    private record Run(String text, @Nullable ImageReplacement image, int width) {}

    private void drawRow(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                         @NonNull Font font, @NonNull List<Run> row, int x, int y, int tint, @Nullable Boolean shadow) {
        for (val run : row) {
            val image = run.image();
            if (image == null) {
                if (shadow == null) graphics.text(font, run.text(), x, y, tint);
                else graphics.text(font, run.text(), x, y, tint, shadow);
            } else {
                int imageY = y + Math.max(0, font.lineHeight - image.height()) / 2;
                context.drawTexture(graphics, this,
                    new GuiBounds(x, imageY, image.width(), image.height()), image.path());
            }
            x += run.width();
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
