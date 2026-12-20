package pers.neige.engine.effect.weapon;

import pers.neige.engine.platform.ServerAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.PlayerAccess;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.engine.utils.condition.item.ItemSource;

/** The client only reports ordinary key edges. The server owns the weapon and the combo graph. */
public record WeaponRules(@NonNull Map<String, List<Weapon>> starters, @NonNull Set<String> inputs) {
    private record Step(@NonNull String id, @NonNull String input, long cooldown, long window,
                        @NonNull Map<String, String> next, @NonNull Action actions) {}
    private record Weapon(@NonNull String id, @NonNull ItemMatcher item, boolean offHand,
                          @Nullable PlayerAccess condition,
                          @NonNull Map<String, String> start, @NonNull Map<String, Step> steps) {}

    public static final class Combo {
        private @Nullable Weapon weapon;
        private @Nullable Step last;
        private @Nullable ItemStack stack;
        private @Nullable UUID world;
        private int slot;
        private long time;
        private boolean executing;

        public void reset() {
            weapon = null;
            stack = null;
        }
    }

    public static @NonNull WeaponRules load(@NonNull ConfigurationSection folder, @NonNull Set<String> keys,
                                     @NonNull GuiActionManager actions, @NonNull Map<String, ItemCondition> named) throws IOException {
        val starters = new HashMap<String, List<Weapon>>();
        val allInputs = new HashSet<String>();
        for (val id : folder.getKeys(false)) {
            val config = folder.getConfigurationSection(id);
            if (config == null || !config.getBoolean("enabled", true)) continue;
            val nodes = config.getConfigurationSection("steps");
            val item = ItemMatcher.load(config, "weapons/ 中 " + id, named);
            val hand = config.getString("hand", "main-hand");
            if (!hand.equals("main-hand") && !hand.equals("off-hand")) {
                throw new IOException("weapons/ 中 " + id + " 的 hand 应为 main-hand 或 off-hand");
            }
            if (nodes == null) throw new IOException("weapons/ 中 " + id + " 缺少 steps");
            val inputs = new LinkedHashMap<String, String>();
            for (val name : nodes.getKeys(false)) {
                val node = nodes.getConfigurationSection(name);
                val key = node == null ? "" : node.getString("input", "");
                if (node == null || !validInput(key, keys) || !node.contains("actions")) {
                    throw new IOException("weapons/ 中 " + id + "." + name + " 缺少有效输入或动作");
                }
                inputs.put(name, key);
            }
            val start = branches(id, config.getStringList("start"), inputs);
            if (start.isEmpty()) throw new IOException("weapons/ 中 " + id + " 需要设置 start");
            val steps = new HashMap<String, Step>();
            for (val name : inputs.keySet()) {
                val node = nodes.getConfigurationSection(name);
                val next = branches(id, node.getStringList("next"), inputs);
                val cooldown = node.getInt("cooldown-ticks", 2);
                val window = node.getInt("window-ticks", 15);
                if (cooldown < 0 || cooldown > 72000 || window < 1 || window > 72000
                    || !next.isEmpty() && window <= cooldown
                    || node.contains("cooldown-ticks") && !node.isInt("cooldown-ticks")
                    || node.contains("window-ticks") && !node.isInt("window-ticks")
                    || node.contains("next") && !node.isList("next")) {
                    throw new IOException("weapons/ 中 " + id + "." + name + " 的冷却、连击窗口或 next 无效");
                }
                steps.put(name, new Step(name, inputs.get(name), cooldown * 50_000_000L, window * 50_000_000L,
                    next, actions.compile(node.get("actions"))));
            }
            allInputs.addAll(inputs.values());
            val condition = PlayerAccess.load("weaponId", id, config.get("condition"), config.get("permission"),
                PlayerAccess.compiler(actions));
            val weapon = new Weapon(id, item, hand.equals("off-hand"), condition, start, Map.copyOf(steps));
            for (val input : start.keySet()) starters.computeIfAbsent(input, ignored -> new ArrayList<>()).add(weapon);
        }
        starters.replaceAll((input, choices) -> List.copyOf(choices));
        return new WeaponRules(Map.copyOf(starters), Set.copyOf(allInputs));
    }

    public static boolean validInput(@NonNull String input, @NonNull Set<String> keys) {
        if (input.equals("left") || input.equals("right")) return true;
        val parts = input.split(":", -1);
        return parts.length == 3 && parts[0].equals("key") && keys.contains(parts[1])
            && switch (parts[2]) {
                case "press", "release", "short", "long" -> true;
                default -> false;
            };
    }

    static @NonNull Map<String, String> branches(@NonNull String id, @NonNull List<String> names,
                                                 @NonNull Map<String, String> inputs) throws IOException {
        val result = new HashMap<String, String>();
        for (val name : names) {
            val input = inputs.get(name);
            if (input == null || result.put(input, name) != null) {
                throw new IOException("weapons/ 中 " + id + " 的连击分支不存在或输入重复 " + name);
            }
        }
        return Map.copyOf(result);
    }

    public void input(@NonNull NeigeEnginePlugin plugin, @NonNull Player player, @NonNull Combo combo, @NonNull String input) {
        if (combo.executing || !inputs.contains(input) || player.isDead()) return;
        val now = System.nanoTime();
        if (combo.last != null && now - combo.time < combo.last.cooldown) return;
        Held main = null;
        Held off = null;
        if (combo.weapon != null) {
            val held = new Held(held(player, combo.weapon));
            if (combo.weapon.offHand) off = held;
            else main = held;
            if (now - combo.time >= combo.last.window || !player.getWorld().getUID().equals(combo.world)
                || player.getInventory().getHeldItemSlot() != combo.slot || !sameWeapon(held.stack, combo.stack)) {
                combo.reset();
            } else {
                val next = combo.last.next.get(input);
                if (next != null) {
                    if (!apply(plugin, player, combo, combo.weapon, next, now, held)) combo.reset();
                    return;
                }
            }
        }
        for (val weapon : starters.getOrDefault(input, List.of())) {
            if (weapon.offHand) {
                if (off == null) off = new Held(held(player, weapon));
            } else if (main == null) main = new Held(held(player, weapon));
            if (apply(plugin, player, combo, weapon, weapon.start.get(input), now, weapon.offHand ? off : main)) return;
        }
    }

    private record Held(@NonNull ItemStack stack, @NonNull ItemSource source) {
        Held(@NonNull ItemStack stack) { this(stack, new ItemSource.ItemStackSource(stack)); }
    }

    private static boolean sameWeapon(@NonNull ItemStack held, @NonNull ItemStack previous) {
        if (held.isSimilar(previous)) return true;
        // Vanilla applies durability wear after the damage event that started the combo.
        return held.getType() == previous.getType() && ServerAccess.worn(held, previous);
    }

    private static @NonNull ItemStack held(@NonNull Player player, @NonNull Weapon weapon) {
        val inventory = player.getInventory();
        return weapon.offHand ? inventory.getItemInOffHand() : inventory.getItemInMainHand();
    }

    private static boolean apply(@NonNull NeigeEnginePlugin plugin, @NonNull Player player, @NonNull Combo combo,
                                 @NonNull Weapon weapon, @NonNull String next, long now, @NonNull Held held) {
        val stack = held.stack;
        if (stack.getType().isAir() || !weapon.item.matches(held.source)) return false;
        val step = weapon.steps.get(next);
        val params = new HashMap<String, Object>();
        params.put("weaponId", weapon.id);
        params.put("weaponStep", step.id);
        params.put("weaponInput", step.input);
        params.put("weaponHand", weapon.offHand ? "off-hand" : "main-hand");
        params.put("effects", plugin.getEffects());
        val context = ActionContext.builder().caster(player).params(params).global(new HashMap<>()).build();
        if (weapon.condition != null && !weapon.condition.allows(context)) return false;
        combo.time = now;
        combo.last = step;
        if (step.next.isEmpty()) combo.reset();
        else {
            combo.weapon = weapon;
            combo.stack = stack.clone();
            combo.world = player.getWorld().getUID();
            combo.slot = player.getInventory().getHeldItemSlot();
        }
        plugin.recordEvent("weapon:" + weapon.id + ":" + step.id);
        combo.executing = true;
        try {
            step.actions.eval(context);
        } finally {
            combo.executing = false;
        }
        return true;
    }
}
