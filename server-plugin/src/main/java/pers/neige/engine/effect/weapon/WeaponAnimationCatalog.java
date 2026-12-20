package pers.neige.engine.effect.weapon;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;

/** Animation redirects only. Combat inputs and combo actions belong to WeaponRules. */
public record WeaponAnimationCatalog(@NonNull NbtCompound all, @NonNull NbtCompound base) {
    public static final @NonNull WeaponAnimationCatalog EMPTY = new WeaponAnimationCatalog(new NbtCompound(), new NbtCompound());
    private static final int REQUIRED = ClientCapabilities.WEAPON_ANIMATIONS | ClientCapabilities.ENTITY_MODEL
        | ClientCapabilities.ITEM_COMPONENTS | ClientCapabilities.ITEM_RULES;
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "priority", "model", "bone", "hand",
        "item-condition", "rule", "attack", "use");

    private record Entry(@NonNull String id, int priority, @NonNull NbtCompound data) {}

    public static @NonNull WeaponAnimationCatalog load(@NonNull ConfigurationSection folder,
                                               @NonNull Map<String, ItemCondition> named,
                                               @NonNull NbtCompound effects) throws IOException {
        val entries = new ArrayList<Entry>();
        for (val id : folder.getKeys(false)) {
            val config = folder.getConfigurationSection(id);
            val source = "weapon-animations/ 中 " + id;
            if (id.isBlank() || config == null) throw new IOException(source + " 需要非空标识与配置节");
            if (config.contains("enabled") && !config.isBoolean("enabled")) throw new IOException(source + " 的 enabled 应为布尔值");
            if (!config.getBoolean("enabled", true)) continue;
            for (val key : config.getKeys(false)) {
                if (!FIELDS.contains(key)) throw new IOException(source + " 存在未知字段 " + key);
            }
            if (config.contains("priority") && !config.isInt("priority")) throw new IOException(source + " 的 priority 应为整数");
            val model = config.getString("model", "");
            val preset = effects.getCompound(model);
            if (!config.isString("model") || preset == null || !"model".equals(preset.getString("type", ""))) {
                throw new IOException(source + " 的 model 应引用已配置的模型预设");
            }
            val data = new NbtCompound().putString("model", model);
            if (config.contains("bone")) {
                val bone = config.getString("bone", "");
                val layers = preset.getCompound("animation-layers");
                if (!config.isString("bone") || bone.isBlank() || layers == null || layers.getCompound(bone) == null) {
                    throw new IOException(source + " 的 bone 应引用 " + model + " 的 animation-layers 中已有的骨骼");
                }
                data.putString("bone", bone);
            } else if (preset.getCompound("state-clips") == null) {
                throw new IOException(source + " 需要在模型 " + model + " 中配置 state-clips");
            }
            val hand = switch (config.getString("hand", "any")) {
                case "main-hand", "main" -> "main";
                case "off-hand", "off" -> "off";
                case "any" -> "any";
                default -> throw new IOException(source + " 的 hand 应为 main-hand、off-hand 或 any");
            };
            data.putString("hand", hand);
            for (val key : Set.of("attack", "use")) {
                if (!config.contains(key)) continue;
                val clip = config.getString(key, "");
                if (!config.isString(key) || clip.isBlank() || clip.length() > 128) {
                    throw new IOException(source + " 的 " + key + " 需要长度不超过 128 的非空动作名");
                }
                data.putString(key, clip);
            }
            if (!data.contains("attack") && !data.contains("use")) throw new IOException(source + " 至少应配置 attack 或 use");
            val matcher = ItemMatcher.load(config, source, named);
            if (!matcher.inline().isEmpty()) data.put("item-condition", matcher.inline());
            if (!matcher.expression().isEmpty()) data.putString("rule", matcher.expression());
            entries.add(new Entry(id, config.getInt("priority"), data));
        }
        if (entries.isEmpty()) return EMPTY;
        // Stable sort and NBT insertion order retain file and declaration order on ties.
        entries.sort(Comparator.comparingInt(Entry::priority).reversed());
        val all = new NbtCompound();
        val base = new NbtCompound();
        for (val entry : entries) {
            all.putCompound(entry.id(), entry.data());
            if (!entry.data().contains("bone")) base.putCompound(entry.id(), entry.data());
        }
        return new WeaponAnimationCatalog(all, base);
    }

    public void writeTo(@NonNull NbtCompound reply, @NonNull ClientLink link) {
        if (!link.ready() || !link.supports(REQUIRED)) return;
        val packet = link.supports(ClientCapabilities.ANIMATION_LAYERS) ? all : base;
        if (!packet.values().isEmpty()) reply.putCompound("weapon-animations", packet);
    }
}
