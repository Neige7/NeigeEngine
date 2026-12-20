package pers.neige.engine.common.gui;

import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Native editors index strings in UTF-16 units. Keep the same limits on both sides. */
public record GuiInputData(boolean multiline, int maxLength) {
    public GuiInputData {
        if (maxLength < 1 || maxLength > 4096) throw new IllegalArgumentException("max-length 必须为 1..4096 的整数");
    }

    public static boolean isInput(@NonNull String type) {
        return "input".equals(type) || "textbox".equals(type) || "textarea".equals(type);
    }

    public static @NonNull GuiInputData read(@NonNull String type, @Nullable Object limit) {
        val multiline = "textarea".equals(type);
        if (limit == null) return new GuiInputData(multiline, multiline ? 1024 : 32);
        if (!(limit instanceof Number number) || number.doubleValue() != number.intValue()) {
            throw new IllegalArgumentException("max-length 必须为整数");
        }
        return new GuiInputData(multiline, number.intValue());
    }

    public @NonNull String normalize(@NonNull String text) {
        val value = multiline ? text.replace("\r\n", "\n").replace('\r', '\n')
            : text.replace("\r", "").replace("\n", "");
        if (value.length() <= maxLength) return value;
        val end = Character.isHighSurrogate(value.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return value.substring(0, end);
    }
}
