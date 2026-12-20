package pers.neige.engine.effect.block;

import pers.neige.engine.platform.ServerAccess;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.PlayerAccess;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.engine.utils.condition.item.ItemSource;

/** One immutable batch. Determine the block's identity before applying player restrictions. */
record CustomBlockRules(@NonNull Map<String, Definition> definitions) {
    static final @NonNull CustomBlockRules EMPTY = new CustomBlockRules(Map.of());
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "carrier", "model", "replace", "place", "break");
    private static final @NonNull Set<String> PLACE_FIELDS = Set.of("item-condition", "rule", "condition");
    private static final @NonNull Set<String> BREAK_FIELDS = Set.of("item-condition", "rule", "condition", "speed-multiplier");

    record Definition(@NonNull String id, @NonNull ItemMatcher placement, @Nullable PlayerAccess placeCondition,
                      @Nullable ItemMatcher tool, @Nullable PlayerAccess breakCondition,
                      @Nullable String model, boolean replace, double speedMultiplier) {
        @NonNull Material carrier() {
            return Material.STONE;
        }

        boolean allowsPlace(@NonNull Player player, @NonNull GuiActionManager actions) {
            return placeCondition == null || placeCondition.allows(player, actions);
        }

        boolean matchesTool(@Nullable ItemStack stack) {
            return tool == null || stack != null && !ServerAccess.empty(stack)
                && tool.matches(new ItemSource.ItemStackSource(stack));
        }

        boolean allowsBreak(@NonNull Player player, @Nullable ItemStack stack, @NonNull GuiActionManager actions) {
            return speedMultiplier > 0 && matchesTool(stack) && (breakCondition == null || breakCondition.allows(player, actions));
        }
    }

    static boolean validId(@Nullable String id) {
        return id != null && id.length() <= 128 && !id.isBlank() && id.equals(id.strip())
            && id.chars().noneMatch(Character::isISOControl);
    }

    static @NonNull CustomBlockRules load(@NonNull ConfigurationSection folder, @NonNull Map<String, ItemCondition> named,
                                          @NonNull GuiActionManager actions, @NonNull NbtCompound presets) throws IOException {
        return load(folder, named, PlayerAccess.compiler(actions), presets);
    }

    static @NonNull CustomBlockRules load(@NonNull ConfigurationSection folder, @NonNull Map<String, ItemCondition> named,
                                          @NonNull PlayerAccess.Compiler compiler, @NonNull NbtCompound presets) throws IOException {
        val loaded = new LinkedHashMap<String, Definition>();
        for (val id : folder.getKeys(false).stream().sorted().toList()) {
            if (!validId(id)) throw new IOException("custom-blocks/ 中方块标识应为 1 至 128 个字符，不能含控制符或首尾空白");
            val source = "custom-blocks/ 中 " + id;
            val config = folder.getConfigurationSection(id);
            if (config == null) throw new IOException(source + " 需要配置节");
            if (config.contains("enabled") && !config.isBoolean("enabled")) throw new IOException(source + " 的 enabled 应为布尔值");
            if (!config.getBoolean("enabled", true)) continue;
            validateFields(config, source, FIELDS);
            if (!(config.get("carrier") instanceof String carrier)
                || !(carrier.equalsIgnoreCase("STONE") || carrier.equals("minecraft:stone"))) {
                throw new IOException(source + " 的 carrier 当前仅支持 STONE");
            }
            String model = null;
            if (config.contains("model")) {
                if (!(config.get("model") instanceof String reference) || !BlockModelSnapshot.validModel(reference)) {
                    throw new IOException(source + " 的 model 应为 1 至 128 个字符，不能含空白、控制符或使用保留字 restore");
                }
                val preset = presets.getCompound(reference);
                if (preset == null || !"model".equals(preset.getString("type", ""))) {
                    throw new IOException(source + " 的 model 需要引用本次加载的模型预设");
                }
                model = reference;
            }
            if (config.contains("replace") && (model == null || !config.isBoolean("replace"))) {
                throw new IOException(source + " 的 replace 仅能与 model 一起使用，且应为布尔值");
            }
            val place = config.getConfigurationSection("place");
            validateFields(place, source + ".place", PLACE_FIELDS);
            val placement = ItemMatcher.load(place, source + ".place", named);
            val placeCondition = condition(place, id, source + ".place", compiler);
            ItemMatcher tool = null;
            PlayerAccess breakCondition = null;
            double speedMultiplier = 1.0;
            if (config.contains("break")) {
                val breaking = config.getConfigurationSection("break");
                validateFields(breaking, source + ".break", BREAK_FIELDS);
                if (breaking.contains("speed-multiplier")) {
                    speedMultiplier = breaking.getDouble("speed-multiplier", Double.NaN);
                    if (!Double.isFinite(speedMultiplier) || speedMultiplier < 0) {
                        throw new IOException(source + ".break.speed-multiplier 应为大于等于 0 的有限数字，省略时为 1");
                    }
                }
                if (breaking.contains("item-condition") || breaking.contains("rule")) {
                    tool = ItemMatcher.load(breaking, source + ".break", named);
                }
                breakCondition = condition(breaking, id, source + ".break", compiler);
            }
            loaded.put(id, new Definition(id, placement, placeCondition, tool, breakCondition,
                model, config.getBoolean("replace", false), speedMultiplier));
        }
        return loaded.isEmpty() ? EMPTY : new CustomBlockRules(Collections.unmodifiableMap(loaded));
    }

    private static void validateFields(@Nullable ConfigurationSection section, @NonNull String source,
                                       @NonNull Set<String> allowed) throws IOException {
        if (section == null || section.getKeys(false).isEmpty()) throw new IOException(source + " 需要非空配置节");
        for (val key : section.getKeys(false)) {
            if (!allowed.contains(key)) throw new IOException(source + " 存在未知字段 " + key);
        }
    }

    private static @Nullable PlayerAccess condition(@NonNull ConfigurationSection section, @NonNull String id,
                                                    @NonNull String source, @NonNull PlayerAccess.Compiler compiler) throws IOException {
        try {
            return PlayerAccess.load("blockId", id, section.get("condition"), null, compiler);
        } catch (IOException invalid) {
            throw new IOException(source + " 的 condition 无效，" + invalid.getMessage(), invalid);
        }
    }

    /** A denied first match must cancel the placement, never fall through to another rule or vanilla. */
    @Nullable Definition match(@NonNull Material carrier, @NonNull ItemStack stack) {
        if (carrier != Material.STONE || definitions.isEmpty() || ServerAccess.empty(stack)) return null;
        val source = new ItemSource.ItemStackSource(stack);
        for (val definition : definitions.values()) {
            if (definition.placement.matches(source)) return definition;
        }
        return null;
    }

    @Nullable Definition get(@NonNull String id) {
        return definitions.get(id);
    }
}
