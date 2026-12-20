package pers.neige.engine.utils.index.item.legacy.owner;

import lombok.NonNull;
import org.bukkit.inventory.ItemStack;

public interface ItemOwner {
    @NonNull ItemStack getItemStack();
}
