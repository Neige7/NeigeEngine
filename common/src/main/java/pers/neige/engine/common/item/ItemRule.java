package pers.neige.engine.common.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Parsed once per definition. The caller supplies the current stack and the named condition snapshot. */
public record ItemRule(@NonNull Set<String> names, @NonNull Predicate<Predicate<String>> root) {
    public static @NonNull ItemRule compile(@Nullable Map<?, ?> inline, @Nullable String expression) {
        return compile(inline != null && !inline.isEmpty(), expression, "item-condition");
    }

    /** The same expression grammar applies to other condition types with a local "this". */
    public static @NonNull ItemRule compile(boolean local, @Nullable String expression, @NonNull String inlineKey) {
        if (expression == null || expression.isBlank()) {
            if (!local) throw new IllegalArgumentException("需要非空 " + inlineKey + " 或 rule");
            return new ItemRule(Set.of(), test -> test.test("this"));
        }
        return new Parser(expression, local, false, inlineKey).parse();
    }

    /** Only the old protocol accepts single operators and treats "this" as an ordinary name. */
    public static @NonNull ItemRule legacy(@NonNull String expression) {
        return new Parser(expression, false, true, "item-condition").parse();
    }

    public boolean test(@NonNull Predicate<String> matches) {
        return root.test(matches);
    }

    /** Only the original, single named reference can skip the general predicate and reference scan. */
    public @Nullable String directName() {
        return root instanceof Direct direct && direct.names == names ? direct.name : null;
    }

    @RequiredArgsConstructor
    private static final class Direct implements Predicate<Predicate<String>> {
        private final @NonNull String name;
        private final @NonNull Set<String> names;

        @Override public boolean test(@NonNull Predicate<String> matches) {
            return matches.test(name);
        }
    }

    @RequiredArgsConstructor
    private static final class Parser {
        private final @NonNull String expression;
        private final boolean local;
        private final boolean legacy;
        private final @NonNull String inlineKey;
        private final @NonNull Set<String> names = new LinkedHashSet<>();
        private boolean repeated;
        private int index;

        private @NonNull ItemRule parse() {
            val result = group('|', 0);
            skip();
            if (index != expression.length()) throw error("多余的符号");
            if (!legacy) names.remove("this");
            // A single referenced name can also mean !name or this || name. Match the entire expression.
            if (!legacy && names.size() == 1 && names.contains(expression)) {
                val single = Set.of(expression);
                return new ItemRule(single, new Direct(expression, single));
            }
            val references = Set.copyOf(names);
            if (!repeated) return new ItemRule(references, result);
            // Memoize only within this evaluation. Short-circuited branches remain lazy.
            return new ItemRule(references, test -> {
                val matches = new HashMap<String, Boolean>();
                Function<String, Boolean> evaluate = test::test;
                return result.test(name -> matches.computeIfAbsent(name, evaluate));
            });
        }

        private @NonNull Predicate<Predicate<String>> group(char operator, int depth) {
            val parts = new ArrayList<Predicate<Predicate<String>>>();
            do {
                parts.add(operator == '|' ? group('&', depth) : unary(depth));
                if (!take(operator)) break;
                if (index < expression.length() && expression.charAt(index) == operator) index++;
                else if (!legacy) throw error("请使用 && 或 ||");
            } while (true);
            if (parts.size() == 1) return parts.get(0);
            val or = operator == '|';
            return test -> {
                for (val part : parts) if (part.test(test) == or) return or;
                return !or;
            };
        }

        private @NonNull Predicate<Predicate<String>> unary(int depth) {
            if (depth > 256) throw error("嵌套超过 256 层");
            if (take('!')) return unary(depth + 1).negate();
            if (take('(')) {
                val child = group('|', depth + 1);
                if (!take(')')) throw error("缺少右括号");
                return child;
            }
            val start = index;
            while (index < expression.length() && "&|()!".indexOf(expression.charAt(index)) < 0) index++;
            val name = expression.substring(start, index).trim();
            if (name.isEmpty()) throw error("缺少条件名");
            if (!legacy && !local && name.equals("this")) throw error("this 需要当前条目的 " + inlineKey);
            if (!names.add(name)) repeated = true;
            return test -> test.test(name);
        }

        private boolean take(char expected) {
            skip();
            if (index == expression.length() || expression.charAt(index) != expected) return false;
            index++;
            return true;
        }

        private void skip() {
            while (index < expression.length() && Character.isWhitespace(expression.charAt(index))) index++;
        }

        private @NonNull IllegalArgumentException error(@NonNull String message) {
            return new IllegalArgumentException("rule 第 " + (index + 1) + " 个字符附近" + message);
        }
    }
}
