package pers.neige.engine.common.entity;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoublePredicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;

/** The same grouping as string conditions, with numeric leaves compiled once for direct comparisons. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HealthPredicate {
    static @NonNull DoublePredicate compile(@NonNull Object raw, @NonNull String key) {
        if (raw instanceof String text) {
            val separator = text.indexOf(':');
            val operator = separator < 0 ? "equals" : text.substring(0, separator).trim().toLowerCase(Locale.ROOT);
            return compare(operator, text.substring(separator + 1).trim(), key);
        }
        if (raw instanceof List<?> list) return list(list, key, false);
        if (!(raw instanceof Map<?, ?> map) || map.isEmpty()) throw invalid(key);
        val children = new DoublePredicate[map.size()];
        int index = 0;
        for (val entry : map.entrySet()) {
            val operator = entry.getKey().toString().toLowerCase(Locale.ROOT);
            val value = entry.getValue();
            children[index++] = switch (operator) {
                case "all" -> compile(value, key);
                case "any" -> value instanceof List<?> list ? list(list, key, true) : compile(value, key);
                case "none" -> (value instanceof List<?> list ? list(list, key, true) : compile(value, key)).negate();
                case "not", "any-not" -> compile(value, key).negate();
                default -> compare(operator, value, key);
            };
        }
        return group(children, false);
    }

    private static @NonNull DoublePredicate list(@NonNull List<?> list, @NonNull String key, boolean any) {
        if (list.isEmpty()) throw invalid(key);
        val children = new DoublePredicate[list.size()];
        for (int i = 0; i < children.length; i++) children[i] = compile(list.get(i), key);
        return group(children, any);
    }

    private static @NonNull DoublePredicate group(@NonNull DoublePredicate[] children, boolean any) {
        if (children.length == 1) return children[0];
        return value -> {
            for (val child : children) if (child.test(value) == any) return any;
            return !any;
        };
    }

    private static @NonNull DoublePredicate compare(@NonNull String operator, @NonNull Object raw, @NonNull String key) {
        final double target;
        try {
            if (raw instanceof Number number) target = number.doubleValue();
            else if (raw instanceof String text) target = Double.parseDouble(text);
            else throw invalid(key);
        } catch (NumberFormatException ignored) {
            throw invalid(key);
        }
        if (!Double.isFinite(target) || target < 0) throw invalid(key);
        return switch (operator) {
            case "equals", "equal", "eq", "等于", "全等", "=", "==" -> value -> value == target;
            case ">" -> value -> value > target;
            case ">=" -> value -> value >= target;
            case "<" -> value -> value < target;
            case "<=" -> value -> value <= target;
            default -> throw invalid(key);
        };
    }

    private static @NonNull IllegalArgumentException invalid(@NonNull String key) {
        return new IllegalArgumentException(key + " 需要有效的数值比较条件，比较值应为非负有限数");
    }
}
