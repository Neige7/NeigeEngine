package pers.neige.engine.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Item helpers retained under the NeigeUtils package and adapted to modern
 * Bukkit item components.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemUtils {

    /**
     * Tries to stack compatible items while preserving the NeigeItems rule
     * that two custom items with different IDs cannot be merged.
     *
     * <p>Unlike a plain {@link ItemStack#isSimilar(ItemStack)} grouping, the
     * custom-item and vanilla-item paths are separated before the expensive
     * NBT comparison.</p>
     */
    public static @NonNull List<ItemStack> stackItems(@NonNull List<ItemStack> items) {
        val niItemsNeedStack = new HashMap<String, List<ItemStack>>();
        val otherItemsNeedStack = new ArrayList<ItemStack>();
        val result = new ArrayList<ItemStack>();

        itemCheck:
        for (val itemStack : items) {
            if (itemStack == null || itemStack.getType() == Material.AIR) {
                continue;
            }
            if (itemStack.getAmount() >= itemStack.getMaxStackSize()) {
                result.add(itemStack);
                continue;
            }

            List<ItemStack> itemsToBeChecked;
            String itemId = null;
            try {
                itemId = pers.neige.neigeitems.utils.ItemUtils.getItemId(itemStack);
            } catch (Throwable ignored) {
                // A vanilla-only test/runtime still uses the vanilla path.
            }
            if (itemId == null) {
                itemsToBeChecked = otherItemsNeedStack;
            } else {
                itemsToBeChecked = niItemsNeedStack.computeIfAbsent(
                    itemId,
                    ignored -> new ArrayList<>()
                );
            }

            val iterator = itemsToBeChecked.iterator();
            while (iterator.hasNext()) {
                val itemNeedStack = iterator.next();
                if (!isSimilar(itemNeedStack, itemStack)) {
                    continue;
                }
                val totalAmount = itemNeedStack.getAmount() + itemStack.getAmount();
                if (totalAmount < itemStack.getMaxStackSize()) {
                    itemNeedStack.setAmount(totalAmount);
                } else if (totalAmount == itemStack.getMaxStackSize()) {
                    iterator.remove();
                    itemStack.setAmount(itemStack.getMaxStackSize());
                    result.add(itemStack);
                } else {
                    val delta = totalAmount - itemStack.getMaxStackSize();
                    itemNeedStack.setAmount(delta);
                    itemStack.setAmount(itemStack.getMaxStackSize());
                    result.add(itemStack);
                }
                continue itemCheck;
            }
            itemsToBeChecked.add(itemStack);
        }

        result.addAll(otherItemsNeedStack);
        niItemsNeedStack.values().forEach(result::addAll);
        return result;
    }

    private static boolean isSimilar(@NonNull ItemStack left, @NonNull ItemStack right) {
        try {
            val type = Class.forName("pers.neige.neigeitems.libs.bot.inker.bukkit.nbt.NbtUtils");
            return (boolean) type.getMethod("isSimilar", ItemStack.class).invoke(null, left, right);
        } catch (Throwable ignored) {
            return left.isSimilar(right);
        }
    }
}
