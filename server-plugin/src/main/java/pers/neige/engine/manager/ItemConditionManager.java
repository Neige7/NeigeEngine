package pers.neige.engine.manager;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.neigeitems.config.ConfigReader;
import pers.neige.engine.utils.condition.item.ConditionContainer;
import pers.neige.engine.utils.condition.item.ConditionInstance;
import pers.neige.engine.utils.condition.item.ItemSource;

/** Owns named item conditions and their immutable batch matcher. */
public final class ItemConditionManager {
    private record Snapshot(@NonNull Map<String, ItemCondition> conditions,
                            @NonNull ConditionContainer<ItemCondition> container) {}

    private volatile @NonNull Snapshot current = new Snapshot(Map.of(), new ConditionContainer<>(List.of()));

    public synchronized void reload(@NonNull File directory) {
        try {
            prepareReload(ConfigFolder.CONDITIONS.loadDirectory(directory.toPath())).run();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @NonNull GuiManager.Prepared prepareReload(@NonNull ConfigurationSection config) throws IOException {
        val loaded = new LinkedHashMap<String, ItemCondition>();
        for (val id : config.getKeys(false)) {
            try {
                ItemMatcher.validateId(id);
                val section = config.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("需要配置节");
                val raw = ItemMatcher.validate(GuiManager.rawMap(section));
                loaded.put(id, new ItemCondition(id, new ConditionInstance(ConfigReader.parse(raw)), raw));
            } catch (IllegalArgumentException error) {
                throw new IOException("item-conditions/ 中 " + id + " 无效，" + error.getMessage(), error);
            }
        }
        val next = new Snapshot(Collections.unmodifiableMap(loaded), new ConditionContainer<>(loaded.values()));
        return new GuiManager.Prepared(next.conditions(), () -> current = next);
    }

    public @NonNull Map<String, ItemCondition> getConditions() {
        return current.conditions();
    }

    public @NonNull ConditionContainer<ItemCondition> getContainer() {
        return current.container();
    }

    @Nullable
    public ItemCondition get(@Nullable String id) {
        return id == null ? null : current.conditions().get(id);
    }

    public boolean matches(@Nullable String expression, @Nullable ItemStack itemStack) {
        if (expression == null || expression.isBlank()) return true;
        val named = current.conditions();
        val rule = ItemRule.legacy(expression);
        if (!named.keySet().containsAll(rule.names())) return false;
        val source = itemStack == null ? null : new ItemSource.ItemStackSource(itemStack);
        return rule.test(id -> named.get(id).getConditionInstance().testSource(source));
    }

    public boolean matches(@Nullable ItemCondition condition, @Nullable ItemStack itemStack) {
        return condition == null || condition.getConditionInstance().test(itemStack);
    }

    // Older clients ignore unknown fields. Withhold the entire mapping, including negated references.
    static boolean requiresComponents(@NonNull Map<String, Map<String, Object>> named, @Nullable Map<?, ?> inline,
                                      @NonNull String id, @NonNull String expression) {
        return references(named, inline, id, expression, ItemConditionManager::usesComponents);
    }

    static boolean requiresCanonicalMaterial(@NonNull Map<String, Map<String, Object>> named, @Nullable Map<?, ?> inline,
                                             @NonNull String id, @NonNull String expression) {
        return references(named, inline, id, expression, ItemConditionManager::usesCanonicalMaterial);
    }

    private static boolean references(@NonNull Map<String, Map<String, Object>> named, @Nullable Map<?, ?> inline,
                                      @NonNull String id, @NonNull String expression, @NonNull Predicate<Object> test) {
        if (test.test(inline) || test.test(named.get(id))) return true;
        if (!expression.isBlank()) for (val key : expression.split("[&|()!]")) {
            if (test.test(named.get(key.trim()))) return true;
        }
        return false;
    }

    // An old client also tries lowercase and namespaced aliases, so e.g. "not DIAMOND" matches a diamond.
    public static boolean usesCanonicalMaterial(@Nullable Object condition) {
        if (condition instanceof Map<?, ?> map) {
            if (map.containsKey("material") && !legacyMaterial(map.get("material"))) return true;
            for (val group : List.of("all", "any", "none", "any-not", "not")) {
                if (usesCanonicalMaterial(map.get(group))) return true;
            }
        } else if (condition instanceof Iterable<?> values) {
            for (val child : values) if (usesCanonicalMaterial(child)) return true;
        }
        return false;
    }

    private static boolean legacyMaterial(@Nullable Object raw) {
        if (raw instanceof String text) {
            return text.matches("(?:(?i:equals|equals-raw|equal|eq|等于|全等|=|==)\\s*:\\s*)?[A-Z][A-Z0-9_]*");
        }
        if (raw instanceof List<?> values) return !values.isEmpty() && values.stream().allMatch(ItemConditionManager::legacyMaterial);
        if (!(raw instanceof Map<?, ?> map) || map.isEmpty()) return false;
        for (val entry : map.entrySet()) {
            val key = String.valueOf(entry.getKey());
            if (key.equals("all") || key.equals("any")) {
                if (!legacyMaterial(entry.getValue())) return false;
            } else if (!legacyMaterial(key + ": " + entry.getValue())) return false;
        }
        return true;
    }

    static boolean usesComponents(@Nullable Object condition) {
        if (condition instanceof Map<?, ?> map) {
            if (map.containsKey("components") || map.containsKey("ignore-color")) return true;
            for (val group : List.of("all", "any", "none", "any-not", "not")) {
                if (usesComponents(map.get(group))) return true;
            }
        } else if (condition instanceof Iterable<?> values) {
            for (val child : values) if (usesComponents(child)) return true;
        }
        return false;
    }

    public @NonNull NbtCompound legacyModels(@NonNull NbtCompound models) {
        return legacyModels(models, current.conditions(), false);
    }

    public static @NonNull NbtCompound legacyModels(@NonNull NbtCompound models,
                                                    @NonNull Map<String, ItemCondition> conditions, boolean components) {
        val named = rawConditions(conditions);
        val result = new NbtCompound();
        for (val entry : models.values().entrySet()) {
            val model = models.getCompound(entry.getKey());
            if (model == null) continue;
            val section = model.getCompound("item-condition");
            val inline = section == null ? null : section.toJava();
            val id = section == null ? model.getString("item-condition", "") : "";
            val expression = model.getString("rule", "");
            if ((components || !requiresComponents(named, inline, id, expression))
                && !requiresCanonicalMaterial(named, inline, id, expression)) {
                result.putTag(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    @NonNull
    public Map<String, Map<String, Object>> rawConditions() {
        return rawConditions(current.conditions());
    }

    private static @NonNull Map<String, Map<String, Object>> rawConditions(@NonNull Map<String, ItemCondition> conditions) {
        val result = new LinkedHashMap<String, Map<String, Object>>();
        for (val condition : conditions.values()) result.put(condition.getId(), condition.getRaw());
        return Collections.unmodifiableMap(result);
    }
}
