package pers.neige.engine.common.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCompound;

/** Resolve every named reference before evaluation, including negated and short-circuited branches. */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class EntityRule {
    private final @NonNull ItemRule rule;
    private final @Nullable String expression;
    private final @NonNull Map<String, EntityCondition> conditions;
    private final @Nullable EntityCondition direct;

    public static @NonNull EntityRule compile(@Nullable EntityCondition inline, @Nullable String expression,
                                               @NonNull Map<String, EntityCondition> named) {
        if (expression != null && expression.isBlank()) throw new IllegalArgumentException("rule 不能为空");
        val rule = ItemRule.compile(inline != null, expression, "entity-condition");
        val conditions = new HashMap<String, EntityCondition>();
        if (inline != null) conditions.put("this", inline);
        for (val id : rule.names()) {
            EntityCondition.validateId(id);
            val condition = named.get(id);
            if (condition == null) throw new IllegalArgumentException("未知实体条件 " + id);
            conditions.put(id, condition);
        }
        val name = rule.directName();
        return new EntityRule(rule, expression, conditions, name == null ? null : conditions.get(name));
    }

    public @NonNull Set<String> names() {
        return rule.names();
    }

    public boolean matches(@NonNull EntityView view) {
        if (direct != null) return direct.matches(view);
        return rule.test(id -> conditions.get(id).matches(view));
    }

    /** Includes the serialized inline condition, even if the expression does not use this. */
    public boolean requiresAdvanced() {
        for (val condition : conditions.values()) if (condition.requiresAdvanced()) return true;
        return false;
    }

    public @NonNull NbtCompound writeTo(@NonNull NbtCompound settings) {
        val inline = conditions.get("this");
        if (inline != null) settings.putCompound("entity-condition", inline.toNbt());
        else settings.remove("entity-condition");
        if (expression != null) settings.putString("rule", expression);
        else settings.remove("rule");
        return settings;
    }

    public static @NonNull EntityRule fromNbt(@NonNull NbtCompound settings, @NonNull Map<String, EntityCondition> named) {
        val inline = settings.getCompound("entity-condition");
        if (inline == null && settings.contains("entity-condition")) throw new IllegalArgumentException("entity-condition 需要配置节");
        val expression = settings.get("rule");
        if (expression != null && !(expression.value() instanceof String)) throw new IllegalArgumentException("rule 需要字符串");
        return compile(inline == null ? null : EntityCondition.fromNbt(inline), settings.getString("rule", null), named);
    }

    /** Only a disjunction of names and types has a lossless representation on old clients. */
    public @Nullable NbtCompound legacy() {
        if (requiresAdvanced() || expression != null && (expression.contains("!") || expression.contains("&"))) return null;
        val names = new NbtCompound();
        val types = new NbtCompound();
        for (val id : rule.names()) if (!conditions.get(id).appendLegacy(names, types)) return null;
        if (rule.test("this"::equals) && !conditions.get("this").appendLegacy(names, types)) return null;
        return new NbtCompound().putCompound("names", names).putCompound("entity-types", types);
    }
}
