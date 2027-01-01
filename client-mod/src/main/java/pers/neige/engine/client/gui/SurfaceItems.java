package pers.neige.engine.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import pers.neige.engine.client.platform.ClientAccess;

/** Per-surface cache for read-only display items received from the server. Clear on surface close. */
public final class SurfaceItems {
    static final int MAX_ENCODED = 16384;
    private final DisplayItemCache<ItemStack> items = new DisplayItemCache<>();
    public void clear() { items.clear(); }

    /** Returns a borrowed item for painting. Do not store it in the player's inventory. */
    public ItemStack get(String key, String value) {
        var client = Minecraft.getInstance();
        var level = client == null ? null : client.level;
        return items.get(level, key, value, ItemStack.EMPTY, bytes -> ClientAccess.displayItem(level, bytes));
    }
}
