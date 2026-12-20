package pers.neige.engine.common.entity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoublePredicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.utils.condition.string.ConditionFactory;
import pers.neige.engine.utils.condition.string.StringCondition;

/** Compile only client-observable fields. Keep the original list and range forms for older clients. */
public final class EntityCondition {
    private static final @NonNull Set<String> FIELDS = Set.of("names", "entity-types", "health", "max-health",
        "name", "ignore-color", "entity-type", "category");
    private static final @NonNull String TYPE_ID = "[a-z0-9_.-]+:[a-z0-9_./-]+";
    private final @NonNull Map<String, Object> advanced = new LinkedHashMap<>();
    private final @NonNull Set<String> names;
    private final @NonNull Set<String> types;
    private final @Nullable StringCondition name, type, category;
    private final boolean ignoreColor;
    private final @Nullable DoublePredicate health, maxHealth;

    public static @NonNull EntityCondition compile(@NonNull Map<?, ?> data) {
        if (data.isEmpty() || data.keySet().stream().anyMatch(key -> !(key instanceof String) || !FIELDS.contains(key))) {
            throw new IllegalArgumentException("实体条件为空或包含未知字段");
        }
        if (data.containsKey("name") && data.containsKey("names") || data.containsKey("entity-type") && data.containsKey("entity-types")) {
            throw new IllegalArgumentException("name 与 names、entity-type 与 entity-types 分别互斥");
        }
        if (data.containsKey("ignore-color") && (!data.containsKey("name") || !(data.get("ignore-color") instanceof Boolean))) {
            throw new IllegalArgumentException("ignore-color 需要布尔值且仅能与 name 同用");
        }
        return new EntityCondition(data);
    }

    private EntityCondition(@NonNull Map<?, ?> data) {
        names = values(data, "names");
        types = values(data, "entity-types");
        name = text(data, "name");
        type = text(data, "entity-type");
        category = text(data, "category");
        ignoreColor = Boolean.TRUE.equals(data.get("ignore-color"));
        if (data.containsKey("ignore-color")) advanced.put("ignore-color", ignoreColor);
        health = number(data, "health");
        maxHealth = number(data, "max-health");
    }

    private @Nullable StringCondition text(@NonNull Map<?, ?> data, @NonNull String key) {
        if (!data.containsKey(key)) return null;
        val expression = expression(data.get(key));
        val raw = key.equals("entity-type") ? typeIds(expression) : expression;
        if (!ConditionFactory.valid(raw)) throw new IllegalArgumentException(key + " 不是有效的字符串条件");
        advanced.put(key, raw);
        return ConditionFactory.compile(raw);
    }

    private @Nullable DoublePredicate number(@NonNull Map<?, ?> data, @NonNull String key) {
        if (!data.containsKey(key)) return null;
        val value = data.get(key);
        if (value instanceof Map<?, ?> map && (map.containsKey("min") || map.containsKey("max"))) {
            return Range.read(map, key);
        }
        val raw = expression(value);
        advanced.put(key, raw);
        return HealthPredicate.compile(raw, key);
    }

    private static @NonNull Object expression(@Nullable Object raw) {
        if (raw == null) throw new IllegalArgumentException("实体条件不接受空值");
        return ConditionFactory.normalize(raw);
    }

    /** A bare namespaced ID is a literal. Do not rewrite explicit operators or their arguments. */
    private static @NonNull Object typeIds(@NonNull Object raw) {
        if (raw instanceof List<?> list) return list.stream().map(EntityCondition::typeIds).toList();
        if (raw instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            map.forEach((key, value) -> result.put(key.toString(), switch (key.toString().toLowerCase(Locale.ROOT)) {
                case "all", "any", "not", "none", "any-not" -> typeIds(value);
                default -> value;
            }));
            return result;
        }
        if (raw instanceof String text && text.matches(TYPE_ID) && !ConditionFactory.valid(text)) return "equals-raw: " + text;
        return raw;
    }

    boolean requiresAdvanced() {
        return !advanced.isEmpty();
    }

    private static @NonNull Set<String> values(@NonNull Map<?, ?> data, @NonNull String key) {
        if (!data.containsKey(key)) return Set.of();
        if (!(data.get(key) instanceof List<?> list) || list.isEmpty() || list.size() > 128) {
            throw new IllegalArgumentException(key + " 需要 1 到 128 个字符串");
        }
        val result = new LinkedHashSet<String>();
        for (val entry : list) {
            if (!(entry instanceof String text) || text.isBlank() || text.length() > 128
                || key.equals("entity-types") && !text.equals("hostile") && !text.matches(TYPE_ID)) {
                throw new IllegalArgumentException(key + " 中的名称或实体类型无效");
            }
            result.add(text);
        }
        return result;
    }

    private record Range(@Nullable Double min, @Nullable Double max) implements DoublePredicate {
        static @NonNull Range read(@NonNull Map<?, ?> map, @NonNull String key) {
            if (map.keySet().stream().anyMatch(k -> !"min".equals(k) && !"max".equals(k))) {
                throw new IllegalArgumentException(key + " 只支持 min 和 max，至少填写一项");
            }
            val min = bound(map, "min");
            val max = bound(map, "max");
            if (min != null && max != null && min > max) throw new IllegalArgumentException(key + " 下限超过上限");
            return new Range(min, max);
        }

        private static @Nullable Double bound(@NonNull Map<?, ?> map, @NonNull String key) {
            if (!map.containsKey(key)) return null;
            if (map.get(key) instanceof Number number && Double.isFinite(number.doubleValue()) && number.doubleValue() >= 0) {
                return number.doubleValue();
            }
            throw new IllegalArgumentException(key + " 应为非负有限数");
        }

        @Override public boolean test(double value) {
            return (min == null || value >= min) && (max == null || value <= max);
        }

        @NonNull NbtCompound toNbt() {
            val data = new NbtCompound();
            if (min != null) data.putDouble("min", min);
            if (max != null) data.putDouble("max", max);
            return data;
        }
    }

    public boolean matches(@NonNull EntityView view) {
        if (health != null && !matches(health, view.health())) return false;
        if (maxHealth != null && !matches(maxHealth, view.maxHealth())) return false;
        if (category != null && !category.test(view.category())) return false;
        if (type != null && !type.test(view.entityType())) return false;
        if (!types.isEmpty()) {
            val hostile = types.contains("hostile");
            if (!(hostile && view.hostile()) && (hostile && types.size() == 1 || !types.contains(view.entityType()))) return false;
        }
        if (name != null) return name.test(view.name(ignoreColor));
        return names.isEmpty() || names.contains(view.name());
    }

    private static boolean matches(@NonNull DoublePredicate condition, double value) {
        return value >= 0 && Double.isFinite(value) && condition.test(value);
    }

    boolean appendLegacy(@NonNull NbtCompound oldNames, @NonNull NbtCompound oldTypes) {
        if (health != null || maxHealth != null || !names.isEmpty() && !types.isEmpty()) return false;
        for (val name : names) oldNames.putBoolean(name, true);
        for (val type : types) oldTypes.putBoolean(type, true);
        return oldNames.values().size() <= 128 && oldTypes.values().size() <= 128;
    }

    public @NonNull NbtCompound toNbt() {
        val data = NbtCompound.fromMap(advanced);
        if (!names.isEmpty()) data.put("names", names);
        if (!types.isEmpty()) data.put("entity-types", types);
        if (health instanceof Range range) data.putCompound("health", range.toNbt());
        if (maxHealth instanceof Range range) data.putCompound("max-health", range.toNbt());
        return data;
    }

    public static @NonNull EntityCondition fromNbt(@NonNull NbtCompound data) {
        return compile(data.toJava());
    }

    public static void validateId(@NonNull String id) {
        if (id.isBlank() || !id.equals(id.strip()) || id.equals("this") || !id.matches("[^!&|()\\p{Cntrl}]{1,128}")) {
            throw new IllegalArgumentException("实体条件标识无效 " + id);
        }
    }

    public static @NonNull NbtCompound toNbt(@NonNull Map<String, EntityCondition> named) {
        val data = new NbtCompound();
        named.forEach((id, condition) -> {
            validateId(id);
            data.putCompound(id, condition.toNbt());
        });
        return data;
    }

    public static @NonNull Map<String, EntityCondition> readAll(@NonNull NbtCompound data) {
        val named = new LinkedHashMap<String, EntityCondition>();
        for (val id : data.values().keySet()) {
            validateId(id);
            val raw = data.getCompound(id);
            if (raw == null) throw new IllegalArgumentException("实体条件需要配置节 " + id);
            named.put(id, fromNbt(raw));
        }
        return Collections.unmodifiableMap(named);
    }
}
