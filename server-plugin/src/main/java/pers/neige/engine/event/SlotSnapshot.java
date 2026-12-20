package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Server-resolved slot. Persistent stacks have a separate, possibly larger, amount. */
@Getter
public final class SlotSnapshot {
    private final @NonNull String componentId;
    private final @NonNull String identifier;
    private final @Nullable String container;
    private final int slot;
    private final @Nullable ItemStack item;
    private final int amount;

    public SlotSnapshot(@NonNull String componentId, @NonNull String identifier, @Nullable String container,
                        int slot, @Nullable ItemStack item, int amount) {
        this.componentId = componentId;
        this.identifier = identifier;
        this.container = container;
        this.slot = slot;
        this.item = item == null ? null : item.clone();
        this.amount = amount;
    }

    public @Nullable ItemStack getItem() {
        return item == null ? null : item.clone();
    }
}
