package pers.neige.engine.effect.weapon;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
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

/** Visual redirects and optional one-shot actions. Combat inputs and combo actions belong to WeaponRules. */
public record WeaponAnimationCatalog(@NonNull NbtCompound all, @NonNull NbtCompound base,
                                     @NonNull NbtCompound actions, @NonNull Set<String> materials) {
    public static final @NonNull WeaponAnimationCatalog EMPTY = new WeaponAnimationCatalog(new NbtCompound(), new NbtCompound());
    private static final int REQUIRED = ClientCapabilities.WEAPON_ANIMATIONS | ClientCapabilities.ENTITY_MODEL
        | ClientCapabilities.ITEM_COMPONENTS | ClientCapabilities.ITEM_RULES;
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "priority", "model", "bone", "hand",
        "item-condition", "rule", "attack", "use", "strike", "charge", "release", "strike-trail", "projectile-trail");

    public WeaponAnimationCatalog(NbtCompound all, NbtCompound base) {
        this(all, base, new NbtCompound(), Set.of());
    }

    private record Entry(String id, int priority, NbtCompound redirect, NbtCompound action) {}

    public static @NonNull WeaponAnimationCatalog load(@NonNull ConfigurationSection folder,
                                               @NonNull Map<String, ItemCondition> named,
                                               @NonNull NbtCompound effects) throws IOException {
        val entries = new ArrayList<Entry>();
        val materials = new HashSet<String>();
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
            val redirect = new NbtCompound();
            val action = new NbtCompound();
            for (val key : Set.of("attack", "use", "strike", "charge", "release")) {
                if (!config.contains(key)) continue;
                val clip = config.getString(key, "");
                if (!config.isString(key) || clip.isBlank() || clip.length() > 128) {
                    throw new IOException(source + " 的 " + key + " 需要长度不超过 128 的非空动作名");
                }
                ("attack".equals(key) || "use".equals(key) ? redirect : action).putString(key, clip);
            }
            trail(config, source, effects, action, "strike-trail", "strike");
            trail(config, source, effects, action, "projectile-trail", "release");
            if (redirect.values().isEmpty() && action.values().isEmpty()) {
                throw new IOException(source + " 至少应配置 attack、use、strike、charge 或 release");
            }
            if (config.contains("bone")) {
                if (!action.values().isEmpty()) throw new IOException(source + " 的独立武器动作不支持 bone");
                val bone = config.getString("bone", "");
                val layers = preset.getCompound("animation-layers");
                if (!config.isString("bone") || bone.isBlank() || layers == null || layers.getCompound(bone) == null) {
                    throw new IOException(source + " 的 bone 应引用 " + model + " 的 animation-layers 中已有的骨骼");
                }
                redirect.putString("bone", bone);
            } else if (!redirect.values().isEmpty() && preset.getCompound("state-clips") == null) {
                throw new IOException(source + " 需要在模型 " + model + " 中配置 state-clips");
            }
            val hand = switch (config.getString("hand", "any")) {
                case "main-hand", "main" -> "main";
                case "off-hand", "off" -> "off";
                case "any" -> "any";
                default -> throw new IOException(source + " 的 hand 应为 main-hand、off-hand 或 any");
            };
            val matcher = ItemMatcher.load(config, source, named);
            if (action.contains("charge") || action.contains("release")) {
                // Only a required literal material can exclude a weapon. Named rules, negation, etc. stay open.
                val material = matcher.inline().get("material");
                if ((matcher.expression().isEmpty() || "this".equals(matcher.expression()))
                    && material instanceof String value && value.matches("[A-Z0-9_]+")) {
                    materials.add(value.toLowerCase(Locale.ROOT));
                } else materials.add("*");
            }
            for (val data : new NbtCompound[] {redirect, action}) {
                if (data.values().isEmpty()) continue;
                data.putString("model", model).putString("hand", hand);
                if (!matcher.inline().isEmpty()) data.put("item-condition", matcher.inline());
                if (!matcher.expression().isEmpty()) data.putString("rule", matcher.expression());
            }
            entries.add(new Entry(id, config.getInt("priority"), redirect, action));
        }
        if (entries.isEmpty()) return EMPTY;
        // Stable sort and NBT insertion order retain file and declaration order on ties.
        entries.sort(Comparator.comparingInt(Entry::priority).reversed());
        val all = new NbtCompound();
        val base = new NbtCompound();
        val actions = new NbtCompound();
        for (val entry : entries) {
            if (!entry.action().values().isEmpty()) actions.putCompound(entry.id(), entry.action());
            if (entry.redirect().values().isEmpty()) continue;
            all.putCompound(entry.id(), entry.redirect());
            if (!entry.redirect().contains("bone")) base.putCompound(entry.id(), entry.redirect());
        }
        return new WeaponAnimationCatalog(all, base, actions, Set.copyOf(materials));
    }

    private static void trail(ConfigurationSection config, String source, NbtCompound effects,
                              NbtCompound action, String key, String phase) throws IOException {
        if (!config.contains(key)) return;
        if (!action.contains(phase)) throw new IOException(source + " 的 " + key + " 需要配置 " + phase);
        val id = config.getString(key, "");
        val preset = effects.getCompound(id);
        if (!config.isString(key) || id.isBlank() || preset == null || !"trail".equals(preset.getString("type", ""))) {
            throw new IOException(source + " 的 " + key + " 应引用已配置的 trail 预设");
        }
        if ("strike".equals(phase)) {
            val locator = preset.get("locator");
            if (locator == null || !(locator.value() instanceof String name) || name.isBlank()) {
                throw new IOException(source + " 的 " + key + " 需要带定位器 locator 的轨迹");
            }
        } else if (preset.contains("locator")) throw new IOException(source + " 的 " + key + " 不支持 locator");
        action.putString(key, id);
    }

    /** A strike is detected locally. Only charge/release need server-side events. */
    public boolean phases() {
        return !materials.isEmpty();
    }

    public boolean accepts(@NonNull String item) {
        return materials.contains("*") || materials.contains(item.substring(item.indexOf(':') + 1));
    }

    public static boolean supportsActions(@NonNull ClientLink link, int extra) {
        return link.ready() && link.supports(REQUIRED)
            && ClientCapabilities.supportsExtra(extra, ClientCapabilities.PLAYER_WEAPON_ACTIONS);
    }

    public void writeTo(@NonNull NbtCompound reply, @NonNull ClientLink link) {
        writeTo(reply, link, 0);
    }

    public void writeTo(@NonNull NbtCompound reply, @NonNull ClientLink link, int extra) {
        if (!link.ready() || !link.supports(REQUIRED)) return;
        val packet = link.supports(ClientCapabilities.ANIMATION_LAYERS) ? all : base;
        if (!packet.values().isEmpty()) reply.putCompound("weapon-animations", packet);
        if (!actions.values().isEmpty() && supportsActions(link, extra)) reply.putCompound("weapon-actions", actions);
    }
}
