package pers.neige.engine.utils.condition.item;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.manager.GuiManager;
import pers.neige.neigeitems.config.ConfigReader;
import pers.neige.engine.utils.condition.string.ConditionFactory;
import pers.neige.engine.utils.condition.string.StringCondition;
import pers.neige.engine.utils.condition.string.impl.TrueCondition;

/** One complete item condition shared by the platform adapters. */
@Getter
public class ConditionInstance {
    private final @NonNull StringCondition nameCondition;
    private final @NonNull StringCondition nameOrLoreCondition;
    private final @NonNull StringCondition loreCondition;
    private final @NonNull StringCondition allLoreCondition;
    private final @NonNull Map<Integer, StringCondition> indexLoreCondition;
    private final @NonNull StringCondition wholeLoreCondition;
    private final @NonNull Map<String, StringCondition> nbtCondition;
    private final @NonNull Map<String, StringCondition> componentCondition;
    private final @NonNull Map<String, Boolean> componentPresence;
    private final boolean ignoreColor;
    private final @NonNull StringCondition materialCondition;
    private final @NonNull StringCondition damageCondition;
    private final @NonNull StringCondition amountCondition;
    private final boolean needCheckName;
    private final boolean needCheckNameOrLore;
    private final boolean needCheckLoreLine;
    private final boolean needCheckAllLore;
    private final boolean needCheckIndexLore;
    private final boolean needCheckWholeLore;
    private final boolean needCheckLore;
    private final boolean requiresNonEmptyLore;
    private final boolean needCheckNbt;
    private final boolean needCheckMaterial;
    private final boolean needCheckDamage;
    private final boolean needCheckAmount;
    private final boolean empty;

    private static @NonNull StringCondition compile(@Nullable Object raw) {
        return ConditionFactory.compile(raw instanceof ConfigurationSection section ? GuiManager.rawMap(section) : raw);
    }

    // The condition path syntax owns dots in NBT keys and component IDs, not ConfigReader.
    private static @Nullable Map<?, ?> fields(@Nullable Object data) {
        return data instanceof Map<?, ?> map ? map
            : data instanceof ConfigurationSection section ? section.getValues(false) : null;
    }

    public ConditionInstance(@NonNull ConfigReader config) {
        ignoreColor = config.getBoolean("ignore-color", false);
        nameCondition = compile(config.get("name"));
        nameOrLoreCondition = compile(config.get("name-or-lore"));
        loreCondition = compile(config.get("lore"));
        allLoreCondition = compile(config.get("all-lore"));
        val index = new LinkedHashMap<Integer, StringCondition>();
        val indexConfig = config.getConfig("index-lore");
        if (indexConfig != null) {
            for (val key : indexConfig.keySet()) {
                final int indexValue;
                try {
                    indexValue = Integer.parseInt(key);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                val condition = compile(indexConfig.get(key));
                if (!(condition instanceof TrueCondition)) index.put(indexValue, condition);
            }
        }
        indexLoreCondition = Collections.unmodifiableMap(index);
        wholeLoreCondition = compile(config.get("whole-lore"));
        val nbt = new LinkedHashMap<String, StringCondition>();
        val nbtConfig = fields(config.get("nbt"));
        if (nbtConfig != null) for (val entry : nbtConfig.entrySet()) {
            val condition = compile(entry.getValue());
            if (!(condition instanceof TrueCondition)) nbt.put(String.valueOf(entry.getKey()), condition);
        }
        nbtCondition = Collections.unmodifiableMap(nbt);
        val components = new LinkedHashMap<String, StringCondition>();
        val presence = new LinkedHashMap<String, Boolean>();
        val data = config.get("components");
        val fields = fields(data);
        if (data != null && (fields == null || fields.isEmpty())) {
            throw new IllegalArgumentException("components 需要非空的组件标识与条件");
        }
        if (fields != null) for (val entry : fields.entrySet()) {
            val key = String.valueOf(entry.getKey());
            val raw = entry.getValue();
            val nested = raw instanceof Map<?, ?> || raw instanceof ConfigurationSection ? ConfigReader.parse(raw) : null;
            if (nested != null && nested.keySet().contains("exists")) {
                if (nested.keySet().size() != 1 || !(nested.get("exists") instanceof Boolean exists)) {
                    throw new IllegalArgumentException("组件 " + key + " 的 exists 只能单独使用 true 或 false");
                }
                presence.put(key, exists);
            } else {
                if (raw == null) throw new IllegalArgumentException("组件 " + key + " 缺少匹配条件");
                components.put(key, compile(raw));
            }
        }
        componentCondition = Collections.unmodifiableMap(components);
        componentPresence = Collections.unmodifiableMap(presence);
        materialCondition = compile(config.get("material"));
        damageCondition = compile(config.get("damage"));
        amountCondition = compile(config.get("amount"));
        needCheckName = !(nameCondition instanceof TrueCondition);
        needCheckNameOrLore = !(nameOrLoreCondition instanceof TrueCondition);
        needCheckLoreLine = !(loreCondition instanceof TrueCondition);
        needCheckAllLore = !(allLoreCondition instanceof TrueCondition);
        needCheckIndexLore = !indexLoreCondition.isEmpty();
        needCheckWholeLore = !(wholeLoreCondition instanceof TrueCondition);
        needCheckLore = needCheckNameOrLore || needCheckLoreLine || needCheckAllLore
            || needCheckIndexLore || needCheckWholeLore;
        requiresNonEmptyLore = needCheckLoreLine || needCheckAllLore || needCheckIndexLore || needCheckWholeLore;
        needCheckNbt = !nbtCondition.isEmpty();
        needCheckMaterial = !(materialCondition instanceof TrueCondition);
        needCheckDamage = !(damageCondition instanceof TrueCondition);
        needCheckAmount = !(amountCondition instanceof TrueCondition);
        empty = !needCheckName && !needCheckNameOrLore && !needCheckLore && !needCheckNbt
            && componentCondition.isEmpty() && componentPresence.isEmpty()
            && !needCheckMaterial && !needCheckDamage && !needCheckAmount;
    }

    public boolean test(@Nullable ItemStack itemStack) {
        return testSource(itemStack == null ? null : new ItemSource.ItemStackSource(itemStack));
    }

    public boolean testSource(@Nullable ItemSource source) {
        if (empty) return true;
        if (source == null) return false;
        if (needCheckMaterial && !materialCondition.test(source.getMaterial())) return false;
        if (needCheckDamage && !damageCondition.test(source.getDamage())) return false;
        if (needCheckAmount && !amountCondition.test(source.getAmount())) return false;
        @Nullable String name = needCheckName || needCheckNameOrLore ? source.getName(ignoreColor) : null;
        if (needCheckName && (name == null || !nameCondition.test(name))) return false;
        val checkEither = needCheckNameOrLore && (name == null || !nameOrLoreCondition.test(name));
        val lore = checkEither || requiresNonEmptyLore ? source.getLore(ignoreColor) : Collections.<String>emptyList();
        if (checkEither && lore.stream().noneMatch(nameOrLoreCondition::test)) return false;
        if (requiresNonEmptyLore && lore.isEmpty()) return false;
        if (needCheckLoreLine && lore.stream().noneMatch(loreCondition::test)) return false;
        if (needCheckAllLore) for (val line : lore) if (!allLoreCondition.test(line)) return false;
        for (val entry : indexLoreCondition.entrySet()) {
            val index = entry.getKey() < 0 ? lore.size() + entry.getKey() : entry.getKey();
            if (index < 0 || index >= lore.size() || !entry.getValue().test(lore.get(index))) return false;
        }
        if (needCheckWholeLore && !wholeLoreCondition.test(String.join("\n", lore))) return false;
        for (val entry : nbtCondition.entrySet()) {
            val value = source.getNbt(entry.getKey());
            if (value == null || !entry.getValue().test(value)) return false;
        }
        for (val entry : componentPresence.entrySet()) {
            if (!entry.getValue().equals(source.hasComponent(entry.getKey()))) return false;
        }
        for (val entry : componentCondition.entrySet()) {
            val value = source.getComponent(entry.getKey());
            if (value == null || !entry.getValue().test(value)) return false;
        }
        return true;
    }
}
