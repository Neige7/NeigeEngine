package pers.neige.engine.storage;

import com.germmc.mysqlsafermodified.storage.v2.StorageMapV2;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus;
import pers.neige.engine.event.SlotChangeEvent;
import pers.neige.engine.event.SlotChangedEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Supplier;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import lombok.val;

/**
 * One named, per-player slot container. Business methods are deliberately
 * lock-checked like NeigeWarehouse so callers cannot accidentally mix a GUI
 * thread with a save thread.
 */
public final class SlotContainer {
    private final @NonNull User owner;
    @Getter
    private final @NonNull String id;
    private final @NonNull StorageMapV2<Integer, EngineSlot, ConcurrentSkipListMap<Integer, EngineSlot>> handle;
    private final @NonNull NavigableSet<Integer> emptySlots = new TreeSet<>();
    private int emptySlotsMax = -1;
    private int totalAmount;

    SlotContainer(final @NonNull User owner, final @NonNull String id,
                  final @NonNull Map<Integer, EngineSlot> data) {
        this.owner = owner;
        this.id = id;
        this.handle = new StorageMapV2<>(ConcurrentSkipListMap::new, data);
        for (EngineSlot slot : data.values()) {
            if (slot != null) totalAmount += slot.getAmount();
        }
    }

    public @NonNull Player getPlayer() {
        return owner.getPlayer();
    }

    public boolean tryLock() {
        return ((ReentrantReadWriteLock.WriteLock) handle.getGlobalLock()).tryLock();
    }

    public void lock() {
        handle.getGlobalLock().lock();
    }

    public void unlock() {
        handle.getGlobalLock().unlock();
    }

    public @Nullable EngineSlot getSlot(final int slot) {
        return lockLogic(() -> {
            val value = handle.get(slot);
            return value == null ? null : new EngineSlot(value.getClonedItemStack(), value.getAmount());
        });
    }

    public @Nullable EngineSlot getSlotOrEmpty(final int slot) {
        return lockLogic(() -> {
            val value = handle.get(slot);
            return value == null ? null : new EngineSlot(value.getClonedItemStack(), value.getAmount());
        });
    }

    public @NonNull Map<Integer, EngineSlot> getOccupiedSlots(final int maxSlots) {
        return lockLogic(() -> {
            val result = new HashMap<Integer, EngineSlot>();
            for (Map.Entry<Integer, EngineSlot> entry : handle.getHandle().entrySet()) {
                if (entry.getKey() < 0 || entry.getKey() >= maxSlots || entry.getValue() == null) continue;
                val value = entry.getValue();
                result.put(entry.getKey(), new EngineSlot(value.getClonedItemStack(), value.getAmount()));
            }
            return Collections.unmodifiableMap(result);
        });
    }

    public @NonNull Set<Integer> getEmptySlots(final int maxSlots) {
        return lockLogic(() -> {
            val expectedMax = Math.max(0, maxSlots);
            if (emptySlotsMax != expectedMax) {
                emptySlots.clear();
                for (int slot = 0; slot < expectedMax; slot++) {
                    if (handle.get(slot) == null) emptySlots.add(slot);
                }
                emptySlotsMax = expectedMax;
            }
            return Collections.unmodifiableSet(new TreeSet<>(emptySlots));
        });
    }

    public int getTotalAmount() {
        return lockLogic(() -> totalAmount);
    }

    public boolean setSlot(
        final @NonNull Plugin operator,
        final int slot,
        final @Nullable ItemStack itemStack,
        final int amount
    ) {
        return lockLogic(() -> {
            val change = prepare(operator, slot, itemStack, amount);
            if (change == null || !change.current()) return false;
            change.apply();
            change.notifyChanged(operator);
            return true;
        });
    }

    @ApiStatus.Internal
    public record Write(@NonNull SlotContainer container, int slot, @Nullable ItemStack item, int amount) { }

    /**
     * Non-blocking. Hold all storage locks through preflight and commit. The GUI validates
     * the cursor, session and mapped slots again after the last cancellable callback.
     */
    @ApiStatus.Internal
    public static boolean applyBatch(@NonNull Plugin operator, @NonNull List<Write> writes,
                                     @NonNull BooleanSupplier valid, @NonNull Runnable applyInventory) {
        int locked = 0;
        try {
            for (val write : writes) {
                if (!write.container.tryLock()) return false;
                locked++;
            }
            if (!writes.isEmpty() && !valid.getAsBoolean()) return false;
            val pending = new ArrayList<Pending>(writes.size());
            for (val write : writes) {
                val change = write.container.prepare(operator, write.slot, write.item, write.amount);
                if (change == null) return false;
                pending.add(change);
            }
            for (val change : pending) if (!change.current()) return false;
            if (!valid.getAsBoolean()) return false;
            for (val change : pending) change.apply();
            applyInventory.run();
            for (val change : pending) change.notifyChanged(operator);
            return true;
        } finally {
            while (locked > 0) writes.get(--locked).container.unlock();
        }
    }

    private @Nullable Pending prepare(@NonNull Plugin operator, int slot, @Nullable ItemStack item, int amount) {
        val previous = handle.get(slot);
        val empty = item == null || item.getType().isAir() || amount <= 0;
        val event = new SlotChangeEvent(operator, getPlayer(), id, slot,
            previous == null ? null : previous.getClonedItemStack(), previous == null ? 0 : previous.getAmount(),
            empty ? null : item.clone(), empty ? 0 : amount);
        if (!event.call()) return null;
        val accepted = event.getItemStack();
        val next = accepted == null || accepted.getType().isAir() || event.getAmount() <= 0
            ? null : new EngineSlot(accepted, event.getAmount(), true);
        return new Pending(this, slot, previous, next);
    }

    private record Pending(@NonNull SlotContainer container, int slot,
                           @Nullable EngineSlot previous, @Nullable EngineSlot next) {
        private boolean current() {
            return container.handle.get(slot) == previous;
        }

        private void apply() {
            if (next == null) {
                container.handle.remove(slot);
                container.markEmpty(slot);
            } else {
                container.handle.put(slot, next);
                container.markOccupied(slot);
            }
            container.totalAmount += (next == null ? 0 : next.getAmount())
                - (previous == null ? 0 : previous.getAmount());
        }

        private void notifyChanged(@NonNull Plugin operator) {
            new SlotChangedEvent(operator, container.getPlayer(), container.id, slot,
                previous == null ? null : previous.getClonedItemStack(), previous == null ? 0 : previous.getAmount(),
                next == null ? null : next.getClonedItemStack(), next == null ? 0 : next.getAmount()).call();
        }
    }

    public boolean setAmount(final @NonNull Plugin operator, final int slot, final int amount) {
        return lockLogic(() -> {
            val current = handle.get(slot);
            if (current == null) {
                throw new IllegalStateException("Slot " + slot + " in container " + id + " is empty");
            }
            return setSlot(operator, slot, current.getItemStack(), amount);
        });
    }

    public @NonNull Map<Integer, EngineSlot> exportChanges() {
        handle.getGlobalLock().lock();
        try {
            val changes = handle.exportChanges();
            for (Map.Entry<Integer, EngineSlot> entry : changes.entrySet()) {
                val value = entry.getValue();
                if (value != null && value.isNeedSaveItemStack()) {
                    handle.getHandle().put(entry.getKey(), value.saved());
                }
            }
            return changes;
        } finally {
            handle.getGlobalLock().unlock();
        }
    }

    private void markEmpty(final int slot) {
        if (slot >= 0 && emptySlotsMax >= 0 && slot < emptySlotsMax) emptySlots.add(slot);
    }

    private void markOccupied(final int slot) {
        if (slot >= 0 && emptySlotsMax >= 0 && slot < emptySlotsMax) emptySlots.remove(slot);
    }

    private <T> @Nullable T lockLogic(final @NonNull Supplier<T> supplier) {
        val lock = (ReentrantReadWriteLock.WriteLock) handle.getGlobalLock();
        if (!lock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                "SlotContainer operations require the container lock; use tryLock or lock before calling them"
            );
        }
        return supplier.get();
    }
}
