package pers.neige.engine.item;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import pers.neige.engine.common.item.LegacyText;

/** Extract visible literals and translations without visiting hover, click or player-local content. */
@RequiredArgsConstructor
public final class ComponentText {
    private final boolean ignoreColor;
    private final @NonNull LegacyText text = new LegacyText();

    public static @NonNull String render(@NonNull Component root, boolean ignoreColor) {
        val result = new ComponentText(ignoreColor);
        result.visit(root, Style.EMPTY, LegacyText.DEFAULT);
        return result.text.toString();
    }

    private void visit(@NonNull Component node, @NonNull Style parent, int inherited) {
        val style = ignoreColor ? parent : node.getStyle().applyTo(parent);
        int format = style == parent ? inherited : format(style);
        val content = node.getContents();
        if (content instanceof PlainTextContents literal) text.append(literal.text(), format);
        else if (content instanceof TranslatableContents translated) translate(translated, style, format);
        for (val child : node.getSiblings()) visit(child, style, format);
    }

    private static int format(@NonNull Style style) {
        val color = style.getColor();
        return (color == null ? LegacyText.DEFAULT : color.getValue() & 0xffffff)
            | (style.isObfuscated() ? LegacyText.OBFUSCATED : 0)
            | (style.isBold() ? LegacyText.BOLD : 0)
            | (style.isStrikethrough() ? LegacyText.STRIKETHROUGH : 0)
            | (style.isUnderlined() ? LegacyText.UNDERLINED : 0)
            | (style.isItalic() ? LegacyText.ITALIC : 0);
    }

    private void translate(@NonNull TranslatableContents translated, @NonNull Style style, int format) {
        val key = translated.getKey();
        val fallback = translated.getFallback();
        val pattern = Language.DEFAULT_INSTANCE.getOrDefault(key, fallback == null ? key : fallback);
        val args = translated.getArgs();
        text.translate(pattern, format, args.length, i -> {
            if (args[i] instanceof Component child) visit(child, style, format);
            else text.append(String.valueOf(args[i]), format);
        });
    }
}
