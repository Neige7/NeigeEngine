package pers.neige.engine.common.item;

import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;

/** Shared legacy output for component and JSON item text. The low 24 bits store RGB. */
public final class LegacyText {
    public static final int DEFAULT = 1 << 24;
    public static final int OBFUSCATED = 1 << 25;
    public static final int BOLD = 1 << 26;
    public static final int STRIKETHROUGH = 1 << 27;
    public static final int UNDERLINED = 1 << 28;
    public static final int ITALIC = 1 << 29;
    public static final int COLOR = OBFUSCATED - 1;
    private static final @NonNull Pattern ARGUMENT = Pattern.compile("%(?:(\\d+)\\$)?([s%])");
    private static final @NonNull int[] PALETTE = {
        0x000000, 0x0000aa, 0x00aa00, 0x00aaaa, 0xaa0000, 0xaa00aa, 0xffaa00, 0xaaaaaa,
        0x555555, 0x5555ff, 0x55ff55, 0x55ffff, 0xff5555, 0xff55ff, 0xffff55, 0xffffff
    };
    private final @NonNull StringBuilder text = new StringBuilder();
    private int emitted = DEFAULT;

    public static int namedColor(@NonNull String name, int inherited) {
        return switch (name) {
            case "black" -> PALETTE[0];
            case "dark_blue" -> PALETTE[1];
            case "dark_green" -> PALETTE[2];
            case "dark_aqua" -> PALETTE[3];
            case "dark_red" -> PALETTE[4];
            case "dark_purple" -> PALETTE[5];
            case "gold" -> PALETTE[6];
            case "gray" -> PALETTE[7];
            case "dark_gray" -> PALETTE[8];
            case "blue" -> PALETTE[9];
            case "green" -> PALETTE[10];
            case "aqua" -> PALETTE[11];
            case "red" -> PALETTE[12];
            case "light_purple" -> PALETTE[13];
            case "yellow" -> PALETTE[14];
            case "white" -> PALETTE[15];
            case "reset" -> DEFAULT;
            default -> {
                if (name.length() != 7 || name.charAt(0) != '#') yield inherited;
                int value = 0;
                for (int i = 1; i < 7; i++) {
                    int digit = Character.digit(name.charAt(i), 16);
                    if (digit == -1) yield inherited;
                    value = value << 4 | digit;
                }
                yield value;
            }
        };
    }

    public void append(@NonNull String value, int style) {
        if (value.isEmpty()) return;
        if (emitted != style) {
            // A colour also clears every decoration. Dropping one requires reapplying the others.
            int next = style & COLOR;
            if (next != (emitted & COLOR) || (emitted & ~style) != 0) {
                color(next);
                emitted = next;
            }
            int added = style & ~emitted;
            if ((added & OBFUSCATED) != 0) text.append("§k");
            if ((added & BOLD) != 0) text.append("§l");
            if ((added & STRIKETHROUGH) != 0) text.append("§m");
            if ((added & UNDERLINED) != 0) text.append("§n");
            if ((added & ITALIC) != 0) text.append("§o");
            emitted = style;
        }
        text.append(value);
    }

    private void color(int rgb) {
        if (rgb == DEFAULT) {
            text.append("§r");
            return;
        }
        for (int i = 0; i < PALETTE.length; i++) {
            if (rgb == PALETTE[i]) {
                text.append('§').append(Character.forDigit(i, 16));
                return;
            }
        }
        text.append("§x");
        for (int shift = 20; shift >= 0; shift -= 4) text.append('§').append(Character.forDigit(rgb >> shift & 15, 16));
    }

    public void translate(@NonNull String pattern, int style, int count, @NonNull IntConsumer argument) {
        val matcher = ARGUMENT.matcher(pattern);
        int start = 0, next = 0;
        while (matcher.find()) {
            append(pattern.substring(start, matcher.start()), style);
            if (matcher.group(2).equals("%")) append("%", style);
            else {
                val index = matcher.group(1);
                int i = index == null ? next++ : index.length() > 9 ? -1 : Integer.parseInt(index) - 1;
                if (i < 0 || i >= count) append(matcher.group(), style);
                else argument.accept(i);
            }
            start = matcher.end();
        }
        append(pattern.substring(start), style);
    }

    @Override public @NonNull String toString() { return text.toString(); }
}
