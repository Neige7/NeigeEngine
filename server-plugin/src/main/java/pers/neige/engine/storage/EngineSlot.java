package pers.neige.engine.storage;

import org.bukkit.inventory.ItemStack;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** A stack stored in an engine slot. The item itself is normalized to amount one. */
@Getter
public final class EngineSlot {
    private final @NonNull ItemStack itemStack;
    private final int amount;
    private final boolean needSaveItemStack;

    public EngineSlot(final @NonNull ItemStack itemStack, final int amount) {
        this(itemStack, amount, false);
    }

    public EngineSlot(final @NonNull ItemStack itemStack, final int amount, final boolean needSaveItemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            throw new IllegalArgumentException("EngineSlot itemStack must not be empty");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("EngineSlot amount must be greater than zero");
        }
        this.itemStack = itemStack.clone();
        this.itemStack.setAmount(1);
        this.amount = amount;
        this.needSaveItemStack = needSaveItemStack;
    }

    @NonNull
    public ItemStack getClonedItemStack() {
        return itemStack.clone();
    }

    @Nullable
    public EngineSlot withAmount(final int newAmount) {
        if (newAmount <= 0) return null;
        if (newAmount == amount) return this;
        return new EngineSlot(itemStack, newAmount, needSaveItemStack);
    }

    @NonNull
    public EngineSlot saved() {
        return new EngineSlot(itemStack, amount, false);
    }
}
