package pers.neige.engine.effect.block;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import pers.neige.engine.platform.ServerAccess;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.effect.block.CustomBlockStore.Entry;
import pers.neige.engine.event.ClientLinkEvent;
import pers.neige.engine.manager.GuiActionManager;

/**
 * Experimental identities of placed custom blocks, independent of client-side model overrides.
 * All block operations require a loaded chunk on its owning thread. A disabled manager, an
 * unavailable chunk or an unreadable identity causes an IllegalStateException.
 */
@ApiStatus.Experimental
public final class CustomBlockManager implements Listener {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    private final @NonNull CustomBlockStore store;
    private final @NonNull CustomBlockMining mining;
    private final @NonNull AtomicLong modelSequence = new AtomicLong();
    private final @NonNull Map<BlockPlaceEvent, Entry> placements = new ConcurrentHashMap<>();
    private volatile @NonNull Batch batch = new Batch(CustomBlockRules.EMPTY);

    // Entity IDs distinguish reconnects. Keep no player, world or chunk reference between events.
    record Batch(@NonNull CustomBlockRules rules, @NonNull Map<Integer, Dig> digging,
                 @NonNull Map<Integer, BlockDigProgress> attempts, @NonNull Map<Integer, BlockDigProgress.Window> windows,
                 @Nullable CustomBlockSync models) {
        Batch(@NonNull CustomBlockRules rules) {
            this(rules, null);
        }

        Batch(@NonNull CustomBlockRules rules, @Nullable CustomBlockSync models) {
            this(rules, new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), models);
        }

        boolean begin(int entityId, @NonNull Dig dig, boolean delayedDestroy, boolean mayInteract) {
            // An early STOP can settle after the next START, even at the same position.
            if (delayedDestroy || !mayInteract) {
                digging.remove(entityId);
                return false;
            }
            digging.put(entityId, dig);
            return true;
        }

        @Nullable Dig take(@NonNull Player player, @NonNull Block block) {
            return take(player.getEntityId(), block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        @Nullable Dig take(int id, @NonNull UUID world, int x, int y, int z) {
            val dig = digging.get(id);
            if (dig == null || !dig.targets(world, x, y, z)) return null;
            return digging.remove(id);
        }
    }

    record Dig(@NonNull UUID world, int x, int y, int z, @NonNull UUID instance, int slot, @NonNull ItemStack tool,
               @Nullable Integer creativeTick) {
        Dig {
            tool = tool.clone();
        }

        boolean targets(@NonNull UUID world, int x, int y, int z) {
            return this.world.equals(world) && this.x == x && this.y == y && this.z == z;
        }

        boolean matches(@NonNull UUID instance, int slot, @NonNull ItemStack tool, @Nullable Integer creativeTick) {
            return Objects.equals(this.creativeTick, creativeTick) && this.instance.equals(instance)
                && this.slot == slot && this.tool.equals(tool);
        }
    }

    @ApiStatus.Internal
    public CustomBlockManager(@NonNull NeigeEnginePlugin plugin, @NonNull GuiActionManager actions) {
        this.plugin = plugin;
        this.actions = actions;
        this.store = new CustomBlockStore(plugin);
        this.mining = new CustomBlockMining(plugin, store, actions);
        store.onChange(chunk -> {
            val models = batch.models;
            if (models != null) models.changed(chunk);
        });
        val plugins = plugin.getServer().getPluginManager();
        plugins.registerEvents(store, plugin);
        plugins.registerEvents(this, plugin);
    }

    @ApiStatus.Internal
    public @Nullable Runnable prepareReload(@NonNull Map<String, ItemCondition> named) {
        return prepareReload(named, plugin.getEffects().presets());
    }

    public @Nullable Runnable prepareReload(@NonNull Map<String, ItemCondition> named, @NonNull NbtCompound presets) {
        try {
            val source = ConfigFolder.CUSTOM_BLOCKS.load(plugin.getDataFolder().toPath());
            val rules = CustomBlockRules.load(source, named, actions, presets);
            val models = CustomBlockSync.create(plugin, store, rules, presets, modelSequence);
            val next = new Batch(rules, models);
            return () -> batch = next;
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("自定义方块加载失败，保留原配置。"
                + (error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName()));
            return null;
        }
    }

    @ApiStatus.Internal
    public void close() {
        batch = new Batch(CustomBlockRules.EMPTY);
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(store);
        store.close();
        placements.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void ready(@NonNull ClientLinkEvent event) {
        val models = batch.models;
        if (models != null && event.getStage() == ClientLinkEvent.Stage.READY) models.ready(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void sent(@NonNull PlayerChunkLoadEvent event) {
        val models = batch.models;
        if (models != null) models.sent(event.getPlayer(), event.getChunk());
    }

    boolean current(@NonNull CustomBlockSync models) {
        return batch.models == models;
    }

    boolean current(@NonNull Batch expected) {
        return batch == expected;
    }

    public @Nullable CustomBlockSync sync() {
        return batch.models;
    }

    public void blockDig(@NonNull Player player, @NonNull String revision, @NonNull NbtCompound data) {
        mining.input(batch, player, revision, data);
    }

    /**
     * Internal diagnostics, not a stable add-on API. On the player's owner thread returns the number
     * of effective samples from START through the final confirmation, otherwise -1. No history is kept.
     */
    @ApiStatus.Internal
    public int miningStep(@NonNull Player player) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) return -1;
        val progress = batch.attempts.get(player.getEntityId());
        return progress != null && progress.active() ? progress.step() : -1;
    }

    private @Nullable Entry identity(@NonNull Block block) {
        if (!plugin.isEnabled() || plugin.getCustomBlocks() != this) throw new IllegalStateException("Custom blocks disabled");
        return store.get(block);
    }

    /** The stored definition ID, even if the definition has since been disabled or removed. */
    public @Nullable String definitionId(@NonNull Block block) {
        val entry = identity(block);
        return entry == null ? null : entry.definitionId();
    }

    /** The per-placement identity, or null for an ordinary block. Capture it before delayed work. */
    public @Nullable UUID instanceId(@NonNull Block block) {
        val entry = identity(block);
        return entry == null ? null : entry.instanceId();
    }

    /** Removes only the expected identity. Does not change the block, drop items or simulate a break. */
    public boolean unregister(@NonNull Block block, @NonNull UUID expectedInstanceId) {
        val entry = identity(block);
        return entry != null && entry.instanceId().equals(expectedInstanceId) && store.remove(block, entry);
    }

    private static boolean available(@NonNull Cancellable event, @NonNull Player player, @NonNull Block block) {
        if (Bukkit.isOwnedByCurrentRegion(player) && CustomBlockStore.available(block)) return true;
        event.setCancelled(true);
        return false;
    }

    private static boolean active(@NonNull Player player, @NonNull Block block) {
        return player.isOnline() && !player.isDead() && player.getWorld() == block.getWorld();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private void place(@NonNull BlockPlaceEvent event) {
        val block = event.getBlockPlaced();
        if (!event.canBuild() || !available(event, event.getPlayer(), block)
            || block.getType() != Material.STONE || event.getBlockReplacedState().getType() == Material.STONE) return;
        try {
            val definition = batch.rules.match(Material.STONE, event.getItemInHand());
            if (definition != null && (!active(event.getPlayer(), block) || !definition.allowsPlace(event.getPlayer(), actions))) {
                event.setCancelled(true);
                return;
            }
            // A previous break at this coordinate can still be awaiting its next-tick cleanup.
            val previous = store.get(block);
            if (previous != null && !store.remove(block, previous)) {
                event.setCancelled(true);
                return;
            }
            if (definition == null) return;
            val entry = store.put(block, definition.id());
            if (entry == null) event.setCancelled(true);
            else placements.put(event, entry);
        } catch (RuntimeException error) {
            reject(event, block, error);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void placed(@NonNull BlockPlaceEvent event) {
        val entry = placements.remove(event);
        if (entry == null) return;
        val block = event.getBlockPlaced();
        if (!CustomBlockStore.available(block)) return;
        // A later protection listener can still veto the temporary vanilla placement.
        if (event.isCancelled() || !event.canBuild() || block.getType() != entry.material()) store.remove(block, entry);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void start(@NonNull BlockDamageEvent event) {
        val player = event.getPlayer();
        val block = event.getBlock();
        if (!available(event, player, block)) return;
        val current = batch;
        current.digging.remove(player.getEntityId());
        mining.closeWindow(current, player);
        boolean started = false;
        try {
            if (block.getType() != Material.STONE) return;
            if (event.isCancelled()) {
                mining.reject(current, player, block);
                return;
            }
            val entry = store.get(block);
            if (entry == null) return;
            val definition = current.rules.get(entry.definitionId());
            if (definition == null || !active(player, block) || !definition.allowsBreak(player, event.getItemInHand(), actions)) {
                event.setCancelled(true);
                if (definition != null && definition.speedMultiplier() != 1.0) mining.reject(current, player, block);
                return;
            }
            val dig = new Dig(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(),
                entry.instanceId(), player.getInventory().getHeldItemSlot(), event.getItemInHand(), null);
            val delayed = ServerAccess.delayed(player);
            if (definition.speedMultiplier() != 1.0) {
                event.setCancelled(true);
                if (!delayed) started = mining.start(current, player, dig, definition);
                else mining.reject(current, player, block);
                return;
            }
            if (!current.begin(player.getEntityId(), dig, delayed, true)) event.setCancelled(true);
        } catch (RuntimeException error) {
            reject(event, block, error);
        } finally {
            if (!started) mining.stop(current, player);
        }
    }

    // Creative destruction skips BlockDamageEvent, but follows its allowed left click synchronously.
    @EventHandler(priority = EventPriority.MONITOR)
    private void creative(@NonNull PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        val player = event.getPlayer();
        if (!Bukkit.isOwnedByCurrentRegion(player)) return;
        val current = batch;
        boolean denied = event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY;
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        if (denied && event.getClickedBlock() != null) mining.reject(current, player, event.getClickedBlock());
        if (denied || creative) mining.stop(current, player);
        if (!creative) return;
        current.digging.remove(player.getEntityId());
        val block = event.getClickedBlock();
        if (denied || block == null || !CustomBlockStore.available(block) || block.getType() != Material.STONE || !active(player, block)) return;
        final Entry entry;
        try {
            entry = store.get(block);
        } catch (IllegalStateException invalid) {
            // MONITOR only observes. The break listener rejects and reports an unreadable identity.
            return;
        }
        if (entry == null) return;
        val inventory = player.getInventory();
        val dig = new Dig(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), entry.instanceId(),
            inventory.getHeldItemSlot(), inventory.getItemInMainHand(), Bukkit.getCurrentTick());
        // Paper also calls the interaction event on its mayInteract denial path.
        current.begin(player.getEntityId(), dig, ServerAccess.delayed(player),
            ServerAccess.canDig(player, dig.x(), dig.y(), dig.z(), false));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void cancelled(@NonNull BlockDamageEvent event) {
        if (!Bukkit.isOwnedByCurrentRegion(event.getPlayer())) return;
        if (event.isCancelled()) batch.take(event.getPlayer(), event.getBlock());
        else mining.stopAt(batch, event.getPlayer(), event.getBlock()); // Another listener restored vanilla progression.
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private void abort(@NonNull BlockDamageAbortEvent event) {
        if (!Bukkit.isOwnedByCurrentRegion(event.getPlayer())) return;
        val current = batch;
        current.take(event.getPlayer(), event.getBlock());
        mining.stopAt(current, event.getPlayer(), event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void finish(@NonNull BlockBreakEvent event) {
        val player = event.getPlayer();
        val block = event.getBlock();
        if (!available(event, player, block)) return;
        val current = batch;
        val dig = current.take(player, block);
        try {
            if (dig == null && mining.stopAt(current, player, block)) event.setCancelled(true);
            if (event.isCancelled()) return;
            val entry = block.getType() == Material.STONE ? store.get(block) : null;
            if (entry == null) {
                if (dig != null) event.setCancelled(true);
                return;
            }
            val definition = current.rules.get(entry.definitionId());
            if (definition == null || !active(player, block)) {
                event.setCancelled(true);
                return;
            }
            val inventory = player.getInventory();
            val tool = inventory.getItemInMainHand();
            val creativeTick = player.getGameMode() == GameMode.CREATIVE ? Bukkit.getCurrentTick() : null;
            if (dig == null || !dig.matches(entry.instanceId(), inventory.getHeldItemSlot(), tool, creativeTick)) {
                event.setCancelled(true);
                return;
            }
            if (!definition.allowsBreak(player, tool, actions)) {
                event.setCancelled(true);
                return;
            }
            // This event precedes removal. Vanilla alone settles drops, experience and tool wear.
            store.checkReplacement(block, entry);
        } catch (RuntimeException error) {
            reject(event, block, error);
        }
    }

    private void reject(@NonNull Cancellable event, @NonNull Block block, @NonNull RuntimeException error) {
        event.setCancelled(true);
        plugin.getLogger().warning("自定义方块操作失败，已取消。世界 " + block.getWorld().getUID()
            + " 坐标 " + block.getX() + "," + block.getY() + "," + block.getZ() + " " + error.getClass().getSimpleName());
    }

    private void interrupt(@NonNull Player player) {
        val current = batch;
        current.digging.remove(player.getEntityId());
        mining.stop(current, player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void select(@NonNull PlayerItemHeldEvent event) { interrupt(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void swap(@NonNull PlayerSwapHandItemsEvent event) { interrupt(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void mode(@NonNull PlayerGameModeChangeEvent event) { interrupt(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private void death(@NonNull PlayerDeathEvent event) { interrupt(event.getEntity()); }

    @EventHandler(priority = EventPriority.MONITOR)
    private void world(@NonNull PlayerChangedWorldEvent event) { interrupt(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    private void quit(@NonNull PlayerQuitEvent event) {
        val current = batch;
        int id = event.getPlayer().getEntityId();
        current.digging.remove(id);
        current.attempts.remove(id);
        current.windows.remove(id);
    }
}
