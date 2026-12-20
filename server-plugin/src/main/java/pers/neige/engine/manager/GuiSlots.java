package pers.neige.engine.manager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.data.GuiDefinition;
import pers.neige.engine.event.SlotClickEvent;
import pers.neige.engine.event.SlotClickedEvent;
import pers.neige.engine.event.SlotSnapshot;
import pers.neige.engine.gui.GuiComponent;
import pers.neige.engine.storage.SlotContainer;
import pers.neige.engine.storage.SlotUserManager;
import pers.neige.engine.user.GuiInstance;

/** One verified input, including all targets of a drag. Never resolve a slot from a packet identifier. */
@RequiredArgsConstructor
final class GuiSlots {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiInstance instance;
    private final @NonNull String guiId;
    private final @NonNull Player player;
    private final @NonNull List<Binding> bindings = new ArrayList<>();
    private final @NonNull List<SlotChange> changes = new ArrayList<>();
    private boolean rejected;

    static boolean mapped(@NonNull GuiComponent component) {
        return "slot".equalsIgnoreCase(component.type) && booleanValue(component.interact, true)
            && !slotIdentifier(component).isBlank();
    }

    static boolean references(@NonNull GuiDefinition definition, @NonNull String container, int slot) {
        for (val component : definition.components.values()) {
            if (!"slot".equalsIgnoreCase(component.type)) continue;
            val target = resolveSlotTarget(slotIdentifier(component));
            if (target != null && target.kind == SlotKind.STORAGE && target.index == slot
                && container.equals(target.container)) return true;
        }
        return false;
    }

    boolean interact(@NonNull String componentId, @NonNull String action, @NonNull NbtCompound data) {
        if (!data.getBoolean("slot-interaction", false)) return false;
        val drag = "drag".equals(action);
        val number = "number-key".equals(action);
        val hotbar = number ? data.getInt("hotbar-slot", -1) : -1;
        if (number && (hotbar < 0 || hotbar > 8)) return false;
        val button = drag ? data.getInt("drag-button", -1) : "right".equals(action) ? 1 : 0;
        if (button < 0 || button > 1) return false;
        val shift = !drag && !number && data.getBoolean("shift", false);
        val click = number ? ClickType.NUMBER_KEY : button == 1
            ? (shift ? ClickType.SHIFT_RIGHT : ClickType.RIGHT) : (shift ? ClickType.SHIFT_LEFT : ClickType.LEFT);
        if (drag) {
            val ids = data.getList("components");
            if (ids == null || ids.size() == 0 || ids.size() > instance.definition.components.size()) return false;
            val seen = new HashSet<SlotTarget>();
            for (val tag : ids.values()) {
                val id = tag.asString("");
                if (bindings.isEmpty() && !id.equals(componentId)) return false;
                if (!bind(id) || !seen.add(bindings.get(bindings.size() - 1).target)) return false;
            }
        } else if (!bind(componentId)) return false;
        val primary = bindings.get(0).target;
        val cursor = copyOrEmpty(player.getItemOnCursor());
        val event = new SlotClickEvent(player, guiId, instance.sessionId, click, drag, hotbar, cursor,
            bindings.stream().map(binding -> binding.snapshot(binding.value)).toList());
        val key = number ? new SlotTarget(SlotKind.PLAYER, null, hotbar, null) : null;
        val selected = number ? readSlot(player, key) : null;
        event.call();
        if (event.isCancelled() || !unchanged(cursor)
            || number && (selected == null || !selected.equals(readSlot(player, key)))) return false;

        if (drag) drag(cursor, button);
        else if (number) swap(primary, key, selected);
        else if (shift) shift(primary);
        else pickup(primary, cursor, button == 1);
        if (rejected || plugin.guiManager().findInstance(player, guiId, instance.sessionId) != instance) return false;
        val results = new ArrayList<SlotSnapshot>(bindings.size());
        for (val binding : bindings) {
            val value = readSlot(player, binding.target);
            if (value == null) return false;
            results.add(binding.snapshot(value));
        }
        new SlotClickedEvent(event, !changes.isEmpty(), player.getItemOnCursor(), results).call();
        plugin.recordEvent("gui-slot:" + player.getName() + ":" + guiId + ":" + componentId
            + ":" + (changes.isEmpty() ? "unchanged" : "changed"));
        return true;
    }

    private boolean bind(@NonNull String id) {
        val component = instance.definition.components.get(id);
        val state = instance.component(id);
        if (component == null || state == null || !state.isVisible() || !mapped(component)) return false;
        val identifier = slotIdentifier(component);
        val target = canonical(resolveSlotTarget(identifier));
        if (target == null) return false;
        val value = readSlot(player, target);
        if (value == null) return false;
        bindings.add(new Binding(id, identifier, target, value));
        return true;
    }

    // Canonical player indices also catch repeated aliases such as main hand and player_0.
    private @Nullable SlotTarget canonical(@Nullable SlotTarget target) {
        if (target == null || target.kind == SlotKind.STORAGE) return target;
        val inventory = player.getInventory();
        if (target.kind == SlotKind.CONTAINER) {
            val view = player.getOpenInventory();
            if (target.index < 0 || target.index >= view.countSlots()) return null;
            if (!view.getBottomInventory().equals(view.getInventory(target.index))) return target;
        }
        int slot = switch (target.kind) {
            case CONTAINER -> player.getOpenInventory().convertSlot(target.index);
            case MAIN_HAND, SELECTED -> inventory.getHeldItemSlot();
            case OFF_HAND -> 40;
            case ARMOR -> switch (target.name) {
                case "feet" -> 36;
                case "legs" -> 37;
                case "chest" -> 38;
                default -> 39;
            };
            default -> target.index;
        };
        return slot < 0 || slot >= inventory.getSize() ? null : new SlotTarget(SlotKind.PLAYER, null, slot, null);
    }

    private boolean unchanged(@NonNull ItemStack cursor) {
        if (!player.isOnline() || plugin.guiManager().findInstance(player, guiId, instance.sessionId) != instance
            || !cursor.equals(copyOrEmpty(player.getItemOnCursor()))) return false;
        for (val binding : bindings) {
            val state = instance.component(binding.componentId);
            if (state == null || !state.isVisible() || !binding.target.equals(canonical(resolveSlotTarget(binding.identifier)))
                || !binding.value.equals(readSlot(player, binding.target))) return false;
        }
        return true;
    }

    private void pickup(@NonNull SlotTarget target, @NonNull ItemStack cursor, boolean right) {
        val current = bindings.get(0).value;
        if (isEmpty(cursor)) {
            if (current.empty()) return;
            val picked = Math.min(current.item.getMaxStackSize(),
                right ? current.amount - current.amount / 2 : current.amount);
            change(target, current, current.item, current.amount - picked);
            commit(cursor, current.item, picked);
        } else if (current.empty() || current.item.isSimilar(cursor)) {
            val available = cursor.getMaxStackSize() - current.amount;
            val placed = Math.min(right ? 1 : cursor.getAmount(), available);
            if (placed <= 0) return;
            change(target, current, cursor, current.amount + placed);
            commit(cursor, cursor, cursor.getAmount() - placed);
        } else if (!right && current.amount <= current.item.getMaxStackSize()) {
            change(target, current, cursor, cursor.getAmount());
            commit(cursor, current.item, current.amount);
        }
    }

    private void drag(@NonNull ItemStack cursor, int button) {
        if (isEmpty(cursor)) return;
        int remaining = cursor.getAmount();
        int targets = 0;
        for (val binding : bindings) if (binding.capacity(cursor) > 0) targets++;
        for (val binding : bindings) {
            if (remaining == 0) break;
            int capacity = binding.capacity(cursor);
            if (capacity <= 0) continue;
            int count = button == 1 ? 1 : Math.max(1, remaining / targets);
            count = Math.min(count, Math.min(capacity, remaining));
            change(binding.target, binding.value, cursor, binding.value.amount + count);
            remaining -= count;
            targets--;
        }
        if (!changes.isEmpty()) commit(cursor, cursor, remaining);
    }

    private void swap(@NonNull SlotTarget target, @NonNull SlotTarget key, @NonNull SlotValue selected) {
        val value = bindings.get(0).value;
        if (target.equals(key) || value.equals(selected)
            || !value.empty() && value.amount > value.item.getMaxStackSize()) return;
        change(target, value, selected.item, selected.amount);
        change(key, selected, value.item, value.amount);
        val cursor = copyOrEmpty(player.getItemOnCursor());
        commit(cursor, cursor, cursor.getAmount());
    }

    private void shift(@NonNull SlotTarget target) {
        val source = bindings.get(0).value;
        if (source.empty()) return;
        val toPlayer = target.kind != SlotKind.PLAYER;
        val destination = toPlayer ? player.getInventory() : player.getOpenInventory().getTopInventory();
        if (!toPlayer && destination.getType() == InventoryType.PLAYER) return;
        val contents = destination.getStorageContents();
        int remaining = source.amount;
        // Fill matching stacks first. No inventory is touched until storage listeners accept.
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int i = 0; i < contents.length && remaining > 0; i++) {
                val item = contents[i];
                if (isEmpty(item) != (pass == 1) || pass == 0 && !source.item.isSimilar(item)) continue;
                int index = !toPlayer && destination.getType() == InventoryType.CRAFTING ? i + 1 : i;
                val dest = new SlotTarget(toPlayer ? SlotKind.PLAYER : SlotKind.CONTAINER, null, index, null);
                val current = readSlot(player, dest);
                if (current == null || (pass == 1) != current.empty()
                    || pass == 0 && !source.item.isSimilar(current.item)) continue;
                val count = Math.min(remaining, Math.min(source.item.getMaxStackSize(),
                    destination.getMaxStackSize()) - current.amount);
                if (count <= 0) continue;
                change(dest, current, source.item, current.amount + count);
                remaining -= count;
            }
        }
        if (remaining == source.amount) return;
        change(target, source, source.item, remaining);
        val cursor = copyOrEmpty(player.getItemOnCursor());
        commit(cursor, cursor, cursor.getAmount());
    }

    private void change(@NonNull SlotTarget target, @NonNull SlotValue before, @Nullable ItemStack item, int amount) {
        changes.add(new SlotChange(target, before, item, amount));
    }

    private void commit(@NonNull ItemStack cursor, @NonNull ItemStack result, int amount) {
        val writes = new ArrayList<SlotContainer.Write>();
        for (val change : changes) {
            val target = change.target;
            if (target.kind != SlotKind.STORAGE) continue;
            val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
            if (user == null || user.getPlayer() != player) {
                rejected = true;
                return;
            }
            writes.add(new SlotContainer.Write(user.getSlotContainer(target.container),
                target.index, change.item, change.amount));
        }
        rejected = !SlotContainer.applyBatch(plugin, writes, () -> {
            if (!unchanged(cursor)) return false;
            for (val change : changes) {
                if (!change.before.equals(readSlot(player, change.target))) return false;
            }
            return true;
        }, () -> {
            for (val change : changes) {
                val target = change.target;
                if (target.kind == SlotKind.STORAGE) continue;
                val stack = change.item == null || change.amount <= 0 ? null : change.item.clone();
                if (stack != null) stack.setAmount(change.amount);
                if (target.kind == SlotKind.PLAYER) player.getInventory().setItem(target.index, stack);
                else player.getOpenInventory().setItem(target.index, stack);
            }
            if (cursor != result || cursor.getAmount() != amount) setCursorAmount(player, result, amount);
            player.updateInventory();
        });
    }

    private record Binding(@NonNull String componentId, @NonNull String identifier, @NonNull SlotTarget target,
                           @NonNull SlotValue value) {
        private @NonNull SlotSnapshot snapshot(@NonNull SlotValue state) {
            return new SlotSnapshot(componentId, identifier, target.container, target.index, state.item, state.amount);
        }

        private int capacity(@NonNull ItemStack cursor) {
            if (value.empty()) return cursor.getMaxStackSize();
            return value.item.isSimilar(cursor) ? cursor.getMaxStackSize() - value.amount : 0;
        }
    }

    private record SlotChange(@NonNull SlotTarget target, @NonNull SlotValue before,
                              @Nullable ItemStack item, int amount) { }

    @NonNull
    static Map<String, GuiSlotData> slotStates(@NonNull Player player, @NonNull GuiDefinition definition) {
        val result = new LinkedHashMap<String, GuiSlotData>();
        for (val component : definition.components.values()) {
            if (!"slot".equalsIgnoreCase(component.type)) continue;
            val identifier = slotIdentifier(component);
            if (identifier.isBlank()) continue;
            val value = readSlot(player, resolveSlotTarget(identifier));
            if (value == null) continue;
            result.put(component.id, new GuiSlotData(identifier, itemId(value.item), value.amount));
        }
        return result;
    }

    @Nullable
    private static SlotValue readSlot(@NonNull Player player, @Nullable SlotTarget target) {
        if (target == null) return null;
        if (target.kind == SlotKind.STORAGE) {
            val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
            if (user == null || user.getPlayer() != player) return null;
            val container = user.getSlotContainer(target.container);
            if (!container.tryLock()) return null;
            try {
                val value = container.getSlot(target.index);
                if (value == null) return new SlotValue(null, 0);
                val item = value.getClonedItemStack();
                return new SlotValue(item, value.getAmount());
            } finally {
                container.unlock();
            }
        }
        ItemStack item;
        val inventory = player.getInventory();
        switch (target.kind) {
            case PLAYER -> item = target.index >= 0 && target.index < inventory.getSize()
                ? inventory.getItem(target.index) : null;
            case SELECTED -> item = inventory.getItem(inventory.getHeldItemSlot());
            case MAIN_HAND -> item = inventory.getItemInMainHand();
            case OFF_HAND -> item = inventory.getItemInOffHand();
            case ARMOR -> item = armorItem(inventory, target.name);
            case CONTAINER -> item = target.index >= 0 && target.index < player.getOpenInventory().countSlots()
                ? player.getOpenInventory().getItem(target.index) : null;
            default -> item = null;
        }
        if (isEmpty(item)) return new SlotValue(null, 0);
        return new SlotValue(item.clone(), item.getAmount());
    }

    @Nullable
    private static ItemStack armorItem(@NonNull PlayerInventory inventory, @NonNull String name) {
        return switch (name) {
            case "head" -> inventory.getHelmet();
            case "chest" -> inventory.getChestplate();
            case "legs" -> inventory.getLeggings();
            case "feet" -> inventory.getBoots();
            default -> null;
        };
    }

    @Nullable
    private static SlotTarget resolveSlotTarget(@Nullable String rawIdentifier) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) return null;
        var identifier = rawIdentifier.trim();
        var lower = identifier.toLowerCase(Locale.ROOT);
        if (lower.startsWith("storage:")) {
            int separator = identifier.lastIndexOf(':');
            if (separator <= "storage:".length() || separator == identifier.length() - 1) return null;
            return storageTarget(identifier.substring("storage:".length(), separator),
                identifier.substring(separator + 1));
        }
        if (lower.startsWith("storage_")) {
            int separator = identifier.lastIndexOf('_');
            if (separator <= "storage_".length() || separator == identifier.length() - 1) return null;
            return storageTarget(identifier.substring("storage_".length(), separator),
                identifier.substring(separator + 1));
        }
        if (lower.startsWith("germmod_backpack_")) {
            return numericTarget(SlotKind.PLAYER, null,
                identifier.substring("germmod_backpack_".length()));
        }
        if (lower.startsWith("germmod_")) {
            identifier = "player_" + identifier.substring("germmod_".length());
        }
        lower = identifier.toLowerCase(Locale.ROOT);
        if (lower.startsWith("player_")) return playerTarget(identifier.substring("player_".length()));
        if (lower.startsWith("container_")) return containerTarget(identifier.substring("container_".length()));
        return null;
    }

    @Nullable
    private static SlotTarget playerTarget(@NonNull String value) {
        val lower = value.toLowerCase(Locale.ROOT);
        if (lower.matches("\\d+")) return numericTarget(SlotKind.PLAYER, null, lower);
        return switch (lower) {
            case "current", "selected" -> new SlotTarget(SlotKind.SELECTED, null, -1, null);
            case "mainhand", "main-hand", "main_hand" -> new SlotTarget(SlotKind.MAIN_HAND, null, -1, null);
            case "offhand", "off-hand", "off_hand", "shield" -> new SlotTarget(SlotKind.OFF_HAND, null, -1, null);
            case "head", "helmet", "armor_helmet", "armour_helmet" -> armorTarget("head");
            case "chest", "chestplate", "armor_chestplate", "armour_chestplate" -> armorTarget("chest");
            case "leg", "legs", "leggings", "armor_leggings", "armour_leggings" -> armorTarget("legs");
            case "feet", "boots", "armor_boots", "armour_boots" -> armorTarget("feet");
            default -> null;
        };
    }

    @Nullable
    private static SlotTarget containerTarget(@NonNull String value) {
        if (value.matches("\\d+")) return numericTarget(SlotKind.CONTAINER, null, value);
        val coordinates = value.split("[,xX]");
        if (coordinates.length == 2) {
            try {
                val column = Integer.parseInt(coordinates[0]) - 1;
                val row = Integer.parseInt(coordinates[1]) - 1;
                if (column >= 0 && column < 9 && row >= 0) {
                    return new SlotTarget(SlotKind.CONTAINER, null, row * 9 + column, null);
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    @Nullable
    private static SlotTarget numericTarget(@NonNull SlotKind kind, @Nullable String container,
                                            @NonNull String value) {
        try {
            int index = Integer.parseInt(value);
            return index < 0 ? null : new SlotTarget(kind, container, index, null);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @NonNull
    private static SlotTarget armorTarget(@NonNull String name) {
        return new SlotTarget(SlotKind.ARMOR, null, -1, name);
    }

    @Nullable
    private static SlotTarget storageTarget(@NonNull String container, @NonNull String slot) {
        val target = numericTarget(SlotKind.STORAGE, container, slot);
        return target == null || !container.matches("[A-Za-z0-9_-]{1,64}") ? null : target;
    }

    @NonNull
    private static String slotIdentifier(@NonNull GuiComponent component) {
        return component.identifier == null ? "" : String.valueOf(component.identifier).trim();
    }

    @NonNull
    private static String itemId(@Nullable ItemStack item) {
        return isEmpty(item) ? "minecraft:air" : item.getType().getKey().toString();
    }

    private static boolean booleanValue(@Nullable Object value, boolean fallback) {
        if (value instanceof Boolean booleanValue) return booleanValue;
        return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
    }

    private static boolean isEmpty(@Nullable ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    @NonNull
    private static ItemStack copyOrEmpty(@Nullable ItemStack item) {
        return isEmpty(item) ? new ItemStack(Material.AIR) : item.clone();
    }

    private static void setCursorAmount(@NonNull Player player, @NonNull ItemStack cursor, int amount) {
        if (amount <= 0) player.setItemOnCursor(new ItemStack(Material.AIR));
        else {
            ItemStack remaining = cursor.clone();
            remaining.setAmount(amount);
            player.setItemOnCursor(remaining);
        }
    }

    private enum SlotKind { PLAYER, SELECTED, MAIN_HAND, OFF_HAND, ARMOR, CONTAINER, STORAGE }

    private record SlotTarget(@NonNull SlotKind kind, @Nullable String container, int index, @Nullable String name) { }

    private record SlotValue(@Nullable ItemStack item, int amount) {
        private boolean empty() {
            return isEmpty(item) || amount <= 0;
        }
    }
}
