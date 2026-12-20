package pers.neige.engine.event;

import com.germmc.mysqlsafermodified.event.BasicEvent;
import lombok.Getter;
import lombok.NonNull;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

/** Non-cancellable event fired after a persistent slot changes. */
public final class SlotChangedEvent extends BasicEvent {
    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    @Getter private final @NonNull Plugin operator;
    @Getter private final @NonNull Player player;
    @Getter private final @NonNull String container;
    @Getter private final int slot;
    private final @Nullable ItemStack previousItemStack;
    @Getter private final int previousAmount;
    private final @Nullable ItemStack itemStack;
    @Getter private final int amount;

    public SlotChangedEvent(
        final @NonNull Plugin operator,
        final @NonNull Player player,
        final @NonNull String container,
        final int slot,
        final @Nullable ItemStack previousItemStack,
        final int previousAmount,
        final @Nullable ItemStack itemStack,
        final int amount
    ) {
        this.operator = operator;
        this.player = player;
        this.container = container;
        this.slot = slot;
        this.previousItemStack = previousItemStack;
        this.previousAmount = previousAmount;
        this.itemStack = itemStack;
        this.amount = amount;
    }

    @NonNull
    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    @NonNull
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    @Nullable
    public ItemStack getPreviousItemStack() {
        return previousItemStack == null ? null : previousItemStack.clone();
    }

    @Nullable
    public ItemStack getItemStack() {
        return itemStack == null ? null : itemStack.clone();
    }

}
