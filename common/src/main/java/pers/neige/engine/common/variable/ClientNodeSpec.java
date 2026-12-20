package pers.neige.engine.common.variable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;

/** The wire format is public. Validate tree structure without evaluating client expressions on the server. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientNodeSpec {
    public static final int LIMIT = 128;
    public static final @NonNull Set<String> RESERVED = Set.of(
        "amount", "calculation", "chance", "check", "damage", "data", "default", "fastcalc", "format", "gaussian",
        "gui", "gradient", "inherit", "item_id", "js", "join", "lore", "lore_size", "input", "output", "name",
        "nbt", "number", "original-screen", "papi", "player", "component", "regex", "repeat", "string", "strings",
        "type", "var", "weight", "when", "whole_lore", "calc", "string-list", "screen", "original", "vanilla-screen",
        "gui-info", "player-info", "client-player", "gui-component");
    private static final @NonNull Set<String> ROOT = Set.of("enabled", "value", "default-value", "argument", "literals");
    private static final @NonNull Set<String> ARGUMENT = Set.of("key", "type", "min", "max", "min-length", "max-length",
        "read-all", "default", "fail-value", "value", "argument", "literals");
    private static final @NonNull Set<String> LITERAL = Set.of("key", "names", "value", "argument", "literals");

    public static <T> @NonNull VariableTree<T> compile(@NonNull String id, @NonNull Map<?, ?> data,
                                                       @NonNull Function<Object, T> compiler) {
        if (!id.matches("[a-z][a-z0-9_-]{0,63}") || RESERVED.contains(id)) {
            throw new IllegalArgumentException("标识无效或与内置节点重复");
        }
        check(data, ROOT, 0);
        return VariableTree.compile(id, data, compiler);
    }

    private static void check(@NonNull Map<?, ?> data, @NonNull Set<String> allowed, int depth) {
        if (depth > 16 || !allowed.containsAll(data.keySet())) throw new IllegalArgumentException("参数层级或字段无效");
        if (data.get("argument") instanceof Map<?, ?> child) check(child, ARGUMENT, depth + 1);
        if (data.get("literals") instanceof List<?> children) {
            for (val element : children) if (element instanceof Map<?, ?> child) check(child, LITERAL, depth + 1);
        }
    }
}
