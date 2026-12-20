package pers.neige.engine.data;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.ItemNbtPath;
import pers.neige.engine.manager.GuiManager;
import pers.neige.neigeitems.config.ConfigReader;
import pers.neige.engine.utils.condition.item.ConditionInstance;
import pers.neige.engine.utils.condition.item.ItemSource;
import pers.neige.engine.utils.condition.string.ConditionFactory;

/** An entry's local condition never enters the shared namespace. */
public record ItemMatcher(@NonNull Map<String, Object> inline, @NonNull String expression,
                          @NonNull ItemRule rule, @Nullable ConditionInstance local,
                          @NonNull Map<String, ItemCondition> named) {
    public static @NonNull ItemMatcher load(@NonNull ConfigurationSection config, @NonNull String source,
                                             @NonNull Map<String, ItemCondition> named) throws IOException {
        try {
            val section = config.getConfigurationSection("item-condition");
            if (config.contains("item-condition") && section == null) {
                throw new IllegalArgumentException("item-condition 需要完整配置节，引用命名条件请使用 rule");
            }
            if (config.contains("rule") && (!config.isString("rule") || config.getString("rule", "").isBlank())) {
                throw new IllegalArgumentException("rule 需要非空字符串");
            }
            val inline = section == null ? Map.<String, Object>of() : validate(GuiManager.rawMap(section));
            val local = section == null ? null : new ConditionInstance(ConfigReader.parse(inline));
            val expression = config.getString("rule", "").trim();
            val rule = ItemRule.compile(inline, expression);
            checkReferences(rule, named);
            return new ItemMatcher(inline, expression, rule, local, named);
        } catch (IllegalArgumentException error) {
            throw new IOException(source + " 的物品规则错误，" + error.getMessage(), error);
        }
    }

    /** Old mappings and material-based models can use a named ID, inline fields, or neither. */
    public static @NonNull Map<String, Object> legacyInline(@NonNull ConfigurationSection config, @NonNull String source,
                                                           @NonNull Map<String, ItemCondition> named) throws IOException {
        try {
            val condition = config.get("item-condition");
            val expression = config.get("rule");
            if (expression != null) {
                if (!(expression instanceof String text)) throw new IllegalArgumentException("rule 需要字符串");
                if (!text.isBlank()) checkReferences(ItemRule.legacy(text), named);
            }
            if (condition instanceof ConfigurationSection section) return validate(GuiManager.rawMap(section), true);
            if (condition != null && !(condition instanceof String id && (id.isBlank() || named.containsKey(id)))) {
                throw new IllegalArgumentException("item-condition 应为配置节或已存在的条件名");
            }
            return Map.of();
        } catch (IllegalArgumentException error) {
            throw new IOException(source + " 的旧版物品规则错误，" + error.getMessage(), error);
        }
    }

    private static void checkReferences(@NonNull ItemRule rule, @NonNull Map<String, ItemCondition> named) {
        for (val id : rule.names()) {
            if (!named.containsKey(id)) throw new IllegalArgumentException("未知的物品条件 " + id);
        }
    }

    public boolean matches(@NonNull ItemSource source) {
        return rule.test(id -> {
            val condition = id.equals("this") ? local : named.get(id).getConditionInstance();
            return condition != null && condition.testSource(source);
        });
    }

    /** The legacy protocol treats "this" as a name. Modern rules reserve it for the local condition. */
    public static void validateId(@NonNull String id) {
        if (id.isBlank() || !id.equals(id.strip()) || !id.matches("[^!&|()\\p{Cntrl}]{1,128}")) {
            throw new IllegalArgumentException("物品条件标识无效");
        }
    }

    /** Validate once per definition, including unused ones, and make mixed lists safe for NBT. */
    public static @NonNull Map<String, Object> validate(@NonNull Map<String, Object> raw) {
        return validate(raw, false);
    }

    private static @NonNull Map<String, Object> validate(@NonNull Map<String, Object> raw, boolean legacy) {
        val normalized = new LinkedHashMap<String, Object>();
        raw.forEach((key, value) -> {
            if (value == null) throw new IllegalArgumentException("item-condition 的 " + key + " 不能为空");
            normalized.put(key, ConditionFactory.normalize(value));
        });
        checkFields(normalized, legacy);
        return normalized;
    }

    private static void checkFields(@NonNull Map<?, ?> raw, boolean legacy) {
        if (raw.isEmpty() || raw.size() == 1 && raw.containsKey("ignore-color")) {
            throw new IllegalArgumentException("item-condition 需要至少一个匹配条件");
        }
        for (val entry : raw.entrySet()) {
            val key = String.valueOf(entry.getKey());
            val value = entry.getValue();
            boolean valid = switch (key) {
                case "ignore-color" -> value instanceof Boolean;
                case "material", "damage", "amount", "name", "name-or-lore", "lore", "all-lore", "whole-lore" ->
                    ConditionFactory.valid(value);
                case "index-lore", "nbt", "components" -> value instanceof Map<?, ?> map && validPaths(key, map);
                case "all", "any", "none", "any-not", "not" -> legacy && legacyGroup(value);
                default -> false;
            };
            if (!valid) throw new IllegalArgumentException("请检查 item-condition 的 " + key);
        }
    }

    private static boolean legacyGroup(@Nullable Object raw) {
        if (raw instanceof List<?> list) return !list.isEmpty() && list.stream().allMatch(ItemMatcher::legacyGroup);
        if (!(raw instanceof Map<?, ?> map)) return false;
        checkFields(map, true);
        return true;
    }

    private static boolean validPaths(@NonNull String key, @NonNull Map<?, ?> fields) {
        val indices = key.equals("index-lore") ? new HashSet<Integer>() : null;
        for (val field : fields.entrySet()) {
            val name = String.valueOf(field.getKey());
            if (name.isBlank()) return false;
            if (indices != null) {
                try {
                    if (!indices.add(Integer.parseInt(name))) return false;
                } catch (NumberFormatException invalid) {
                    return false;
                }
            } else if (key.equals("components")) {
                val path = name.indexOf('`') < 0 ? List.of(name) : ItemNbtPath.keys(name);
                if (path.contains("") || !path.get(0).matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")) return false;
                if (field.getValue() instanceof Map<?, ?> condition && condition.containsKey("exists")) {
                    if (condition.size() != 1 || !(condition.get("exists") instanceof Boolean)) return false;
                    continue;
                }
            } else if (ItemNbtPath.keys(name).contains("")) return false;
            if (!ConditionFactory.valid(field.getValue())) return false;
        }
        return !fields.isEmpty();
    }
}
