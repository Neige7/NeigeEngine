package pers.neige.engine.client.node.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeResolver;

/** Small value helpers shared by independent node parser implementations. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NodeSupport {

    public static @Nullable Double decimal(@Nullable Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value == null) return null;
        try { return Double.parseDouble(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return null; }
    }

    public static @Nullable Integer integer(@Nullable Object value) {
        if (value instanceof Number number) return number.intValue();
        if (value == null) return null;
        try { return Integer.parseInt(String.valueOf(value)); }
        catch (NumberFormatException ignored) {
            try { return (int) Double.parseDouble(String.valueOf(value)); }
            catch (NumberFormatException ignoredAgain) { return null; }
        }
    }

    public static @Nullable Double decimal(@NonNull List<String> args, int index) {
        return index >= args.size() ? null : decimal(args.get(index));
    }

    public static double decimal(@NonNull List<String> args, int index, double fallback) {
        val value = decimal(args, index);
        return value == null ? fallback : value;
    }

    public static @Nullable Integer integer(@NonNull List<String> args, int index) {
        return index >= args.size() ? null : integer(args.get(index));
    }

    public static int integer(@NonNull List<String> args, int index, int fallback) {
        val value = integer(args, index);
        return value == null ? fallback : value;
    }

    public static @NonNull String rounded(double value, int fixed, @NonNull RoundingMode mode) {
        return BigDecimal.valueOf(value).setScale(Math.max(0, fixed), mode).toPlainString();
    }

    public static @NonNull RoundingMode rounding(@Nullable String value) {
        if (value == null || value.isBlank()) return RoundingMode.HALF_UP;
        try { return RoundingMode.valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return RoundingMode.HALF_UP; }
    }

    public static @NonNull List<String> strings(@Nullable Object value, @NonNull EvaluationContext context,
                                                @NonNull NodeResolver resolver) {
        if (!(value instanceof Iterable<?> iterable)) return List.of();
        val result = new ArrayList<String>();
        for (val entry : iterable) result.add(resolver.parseNested(String.valueOf(entry), context));
        return result;
    }

    public static @Nullable String string(@Nullable Object value, @Nullable String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    public static int color(@NonNull String value) {
        try { return Integer.parseInt(value.replace("#", ""), 16) & 0xFFFFFF; }
        catch (NumberFormatException ignored) { return 0; }
    }

    public static @NonNull String hex(int color) {
        val value = String.format(Locale.ROOT, "%06X", color & 0xFFFFFF);
        val result = new StringBuilder("§x");
        for (char current : value.toCharArray()) result.append('§').append(current);
        return result.toString();
    }

    public static int interpolate(int start, int end, double ratio) {
        int red = channel(start, 16) + (int) ((channel(end, 16) - channel(start, 16)) * ratio);
        int green = channel(start, 8) + (int) ((channel(end, 8) - channel(start, 8)) * ratio);
        int blue = channel(start, 0) + (int) ((channel(end, 0) - channel(start, 0)) * ratio);
        return (red << 16) | (green << 8) | blue;
    }

    private static int channel(int value, int shift) {
        return (value >> shift) & 0xFF;
    }

    public static int regexFlags(@Nullable String flags) {
        if (flags == null) return 0;
        int result = 0;
        for (char flag : flags.toCharArray()) result |= switch (flag) {
            case 'i' -> Pattern.CASE_INSENSITIVE;
            case 'm' -> Pattern.MULTILINE;
            case 's' -> Pattern.DOTALL;
            case 'u' -> Pattern.UNICODE_CASE;
            case 'U' -> Pattern.UNICODE_CHARACTER_CLASS;
            case 'x' -> Pattern.COMMENTS;
            case 'd' -> Pattern.UNIX_LINES;
            case 'l' -> Pattern.LITERAL;
            case 'c' -> Pattern.CANON_EQ;
            default -> 0;
        };
        return result;
    }

    public static @Nullable String regex(@NonNull String mode, @NonNull String value, @NonNull String pattern,
                                         @Nullable String group, @Nullable String def,
                                         @Nullable String replacement, @Nullable String flags,
                                         @Nullable String literalReplacement) {
        try {
            val matcher = Pattern.compile(pattern, regexFlags(flags)).matcher(value);
            return switch (mode) {
                case "matches" -> Boolean.toString(matcher.matches());
                case "find" -> Boolean.toString(matcher.find());
                case "count" -> {
                    int count = 0;
                    while (matcher.find()) count++;
                    yield Integer.toString(count);
                }
                case "group" -> !matcher.find() ? def : group(matcher, group, def);
                case "replace-first" -> replace(matcher, replacement, literalReplacement, true);
                case "replace-all" -> replace(matcher, replacement, literalReplacement, false);
                default -> null;
            };
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static @Nullable String group(@NonNull Matcher matcher, @Nullable String group,
                                          @Nullable String def) {
        try {
            if (group == null || group.isEmpty()) return matcher.group(0);
            try { return matcher.group(Integer.parseInt(group)); }
            catch (NumberFormatException ignored) { return matcher.group(group); }
        } catch (RuntimeException ignored) {
            return def;
        }
    }

    private static @Nullable String replace(@NonNull Matcher matcher, @Nullable String replacement,
                                            @Nullable String literal, boolean first) {
        if (replacement == null) return null;
        boolean quote = "true".equalsIgnoreCase(literal);
        String value = quote ? Matcher.quoteReplacement(replacement) : replacement;
        return first ? matcher.replaceFirst(value) : matcher.replaceAll(value);
    }

    public static @Nullable String stringNode(@NonNull List<String> args) {
        if (args.size() < 2) return null;
        val mode = args.get(0);
        val value = args.get(1);
        return switch (mode) {
            case "lower" -> value.toLowerCase(Locale.ROOT);
            case "upper" -> value.toUpperCase(Locale.ROOT);
            case "trim" -> value.trim();
            case "length" -> Integer.toString(value.length());
            case "contains" -> args.size() > 2 ? Boolean.toString(value.contains(args.get(2))) : null;
            case "starts" -> args.size() > 2 ? Boolean.toString(value.startsWith(args.get(2))) : null;
            case "ends" -> args.size() > 2 ? Boolean.toString(value.endsWith(args.get(2))) : null;
            case "substring" -> substring(value, args.size() > 2 ? args.get(2) : null,
                args.size() > 3 ? args.get(3) : null, args.size() > 4 ? args.get(4) : null);
            case "replace" -> args.size() > 3 ? value.replace(args.get(2), args.get(3)) : null;
            default -> null;
        };
    }

    private static @Nullable String substring(@NonNull String value, @Nullable String startText,
                                              @Nullable String endText, @Nullable String def) {
        val start = integer(startText);
        @Nullable Integer end = endText == null || endText.isEmpty() ? value.length() : integer(endText);
        if (start == null || end == null || start < 0 || end < 0
            || start > value.length() || end > value.length()) return def;
        return value.substring(Math.max(0, Math.min(start, value.length())),
            Math.max(start, Math.min(end, value.length())));
    }

    public static @Nullable String format(@NonNull List<String> args) {
        val value = decimal(args, 0, 0);
        val pattern = args.size() > 1 && !args.get(1).isBlank() ? args.get(1) : "#.#";
        try {
            val formatter = new DecimalFormat(pattern);
            formatter.setRoundingMode(rounding(args.size() > 2 ? args.get(2) : null));
            return formatter.format(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
