package pers.neige.engine.utils.condition.string;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.utils.condition.string.impl.AllCondition;
import pers.neige.engine.utils.condition.string.impl.AnyCondition;
import pers.neige.engine.utils.condition.string.impl.AnyNotCondition;
import pers.neige.engine.utils.condition.string.impl.FalseCondition;
import pers.neige.engine.utils.condition.string.impl.NoneCondition;
import pers.neige.engine.utils.condition.string.impl.NotCondition;
import pers.neige.engine.utils.condition.string.impl.TrueCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.ContainsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.EndsWithCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.EqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.GreaterThanCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.GreaterThanOrEqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LengthEqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LengthGreaterThanCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LengthGreaterThanOrEqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LengthLessThanCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LengthLessThanOrEqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LessThanCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.LessThanOrEqualsCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.RegexCondition;
import pers.neige.engine.utils.condition.string.impl.leaf.StartsWithCondition;

/** Compatible, dependency-light implementation of NeigeUtils string conditions. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ConditionFactory {
    /** NBT lists have one tag type. Wrap mixed condition operands in an equivalent all group. */
    public static @NonNull Object normalize(@NonNull Object raw) {
        return normalize(raw, 0);
    }

    private static @NonNull Object normalize(@Nullable Object raw, int depth) {
        // Count the inserted all groups too, so the wire representation can be normalized again.
        if (depth > 16) throw new IllegalArgumentException("条件嵌套不能超过 16 层");
        if (raw == null) throw new IllegalArgumentException("条件值不能为空");
        if (raw instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            map.forEach((key, value) -> {
                if (key == null) throw new IllegalArgumentException("条件键不能为空");
                result.put(String.valueOf(key), normalize(value, depth + 1));
            });
            return result;
        }
        if (!(raw instanceof List<?> list) || list.isEmpty()) return raw;
        val first = list.get(0);
        if (first == null) throw new IllegalArgumentException("条件值不能为空");
        val type = first instanceof Map ? Map.class : first instanceof List ? List.class : first.getClass();
        val mixed = !list.stream().allMatch(type::isInstance);
        val result = new ArrayList<Object>(list.size());
        for (val item : list) {
            if (mixed && !(item instanceof Map)) result.add(Map.of("all", normalize(item, depth + 2)));
            else result.add(normalize(item, depth + 1));
        }
        return result;
    }

    /** Strict check for new rule definitions, including operators under negation. */
    public static boolean valid(@Nullable Object raw) {
        if (raw instanceof String text) return !text.isBlank() && compileString(text) != FalseCondition.INSTANCE;
        if (raw instanceof List<?> list) return !list.isEmpty() && list.stream().allMatch(ConditionFactory::valid);
        if (!(raw instanceof Map<?, ?> map) || map.isEmpty()) return false;
        for (val entry : map.entrySet()) {
            val key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
            val value = entry.getValue();
            switch (key) {
                case "all", "any", "none", "any-not", "not" -> {
                    if (!valid(value)) return false;
                }
                default -> {
                    if (value == null || value instanceof Map || value instanceof Iterable) return false;
                    val condition = compileOperator(key, value.toString());
                    if (condition == null || condition == FalseCondition.INSTANCE) return false;
                }
            }
        }
        return true;
    }

    public static @NonNull StringCondition compile(@Nullable Object raw) {
        if (raw == null) return TrueCondition.INSTANCE;
        if (raw instanceof String string) return compileString(string);
        if (raw instanceof Iterable<?> iterable) {
            val children = new ArrayList<StringCondition>();
            for (val value : iterable) children.add(compile(value));
            return children.isEmpty() ? FalseCondition.INSTANCE : AllCondition.compile(children);
        }
        if (!(raw instanceof Map<?, ?> config) || config.isEmpty()) return FalseCondition.INSTANCE;
        val children = new ArrayList<StringCondition>();
        for (val entry : config.entrySet()) {
            val key = String.valueOf(entry.getKey());
            val value = entry.getValue();
            switch (key.toLowerCase(Locale.ROOT)) {
                case "all" -> children.add(value instanceof Iterable<?> ? all(compileList(value)) : compile(value));
                case "any" -> children.add(value instanceof Iterable<?> ? any(compileList(value)) : compile(value));
                case "none" -> children.add(value instanceof Iterable<?> ? NoneCondition.compile(compileList(value)) : not(compile(value)));
                case "any-not" -> children.add(value instanceof Iterable<?> ? AnyNotCondition.compile(compileList(value)) : not(compile(value)));
                case "not" -> children.add(not(compile(value)));
                default -> {
                    val condition = compileOperator(key, String.valueOf(value));
                    if (condition != null) children.add(condition);
                }
            }
        }
        return children.isEmpty() ? FalseCondition.INSTANCE : AllCondition.compile(children);
    }

    private static @NonNull List<StringCondition> compileList(@NonNull Object value) {
        val result = new ArrayList<StringCondition>();
        if (value instanceof Iterable<?> iterable) for (val entry : iterable) result.add(compile(entry));
        return result;
    }

    private static @NonNull StringCondition compileString(@NonNull String value) {
        val separator = value.indexOf(':');
        val operator = separator < 0 ? "equals" : value.substring(0, separator).trim();
        val argument = separator < 0 ? value : value.substring(separator + 1).trim();
        val condition = compileOperator(operator, argument);
        return condition == null ? FalseCondition.INSTANCE : condition;
    }

    private static @Nullable StringCondition compileOperator(@NonNull String operator, @NonNull String argument) {
        if (argument.isEmpty()) return FalseCondition.INSTANCE;
        String key = operator.toLowerCase(Locale.ROOT);
        if (key.equals("equals") || key.equals("equal") || key.equals("eq") || key.equals("等于")
            || key.equals("全等") || key.equals("=") || key.equals("==")) {
            return new EqualsCondition(argument.replace('&', '§'));
        }
        if (key.equals("equals-raw")) return new EqualsCondition(argument);
        if (key.equals("contains") || key.equals("contain") || key.equals("包含") || key.equals("模糊")
            || key.equals("ct") || key.equals("c")) {
            return new ContainsCondition(argument.replace('&', '§'));
        }
        if (key.equals("contains-raw")) return new ContainsCondition(argument);
        if (key.equals("starts") || key.equals("starts-with") || key.equals("start") || key.equals("起始")
            || key.equals("开头") || key.equals("st") || key.equals("s")) {
            return new StartsWithCondition(argument.replace('&', '§'));
        }
        if (key.equals("starts-raw")) return new StartsWithCondition(argument);
        if (key.equals("ends") || key.equals("ends-with") || key.equals("end") || key.equals("终止")
            || key.equals("结尾") || key.equals("ed") || key.equals("e")) {
            return new EndsWithCondition(argument.replace('&', '§'));
        }
        if (key.equals("ends-raw")) return new EndsWithCondition(argument);
        if (key.equals("regex") || key.equals("正则") || key.equals("匹配")
            || key.equals("match") || key.equals("matchs") || key.equals("matches")) {
            return RegexCondition.compile(argument);
        }
        if (key.equals(">")) return GreaterThanCondition.compile(argument);
        if (key.equals(">=")) return GreaterThanOrEqualsCondition.compile(argument);
        if (key.equals("<")) return LessThanCondition.compile(argument);
        if (key.equals("<=")) return LessThanOrEqualsCondition.compile(argument);
        if (key.equals("length=") || key.equals("length==") || key.equals("length =")
            || key.equals("length ==") || key.equals("长度=") || key.equals("长度==")
            || key.equals("长度 =") || key.equals("长度 ==")) {
            return LengthEqualsCondition.compile(argument);
        }
        if (key.equals("length>") || key.equals("length >") || key.equals("长度>") || key.equals("长度 >")) {
            return LengthGreaterThanCondition.compile(argument);
        }
        if (key.equals("length>=") || key.equals("length >=") || key.equals("长度>=") || key.equals("长度 >=")) {
            return LengthGreaterThanOrEqualsCondition.compile(argument);
        }
        if (key.equals("length<") || key.equals("length <") || key.equals("长度<") || key.equals("长度 <")) {
            return LengthLessThanCondition.compile(argument);
        }
        if (key.equals("length<=") || key.equals("length <=") || key.equals("长度<=") || key.equals("长度 <=")) {
            return LengthLessThanOrEqualsCondition.compile(argument);
        }
        if (key.equals("length") || key.equals("长度")) {
            try { return new LengthEqualsCondition(Integer.parseInt(argument)); }
            catch (NumberFormatException ignored) { return FalseCondition.INSTANCE; }
        }
        return null;
    }

    private static @NonNull StringCondition all(@NonNull List<StringCondition> children) {
        return input -> {
            for (StringCondition child : children) if (!child.test(input)) return false;
            return true;
        };
    }

    private static @NonNull StringCondition any(@NonNull List<StringCondition> children) {
        return input -> {
            for (StringCondition child : children) if (child.test(input)) return true;
            return false;
        };
    }

    private static @NonNull StringCondition not(@NonNull StringCondition child) {
        return input -> !child.test(input);
    }
}
