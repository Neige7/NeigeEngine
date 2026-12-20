package pers.neige.engine.effect.block;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.effect.block.CustomBlockIndex.Key;

/** Single-block operations always use the original PDC key. Only a chunk snapshot builds the index. */
@RequiredArgsConstructor
final class CustomBlockStore implements Listener {
    static final String PREFIX = "custom-block/";
    private final @NonNull NeigeEnginePlugin plugin;
    private volatile @Nullable CustomBlockIndex index = new CustomBlockIndex(this::warnUnreadable);
    private volatile @Nullable Consumer<Chunk> listener;

    record Entry(@NonNull String definitionId, @NonNull Material material, @NonNull UUID instanceId) {}
    record Placement(int x, int y, int z, @NonNull String definitionId, @NonNull UUID instanceId) {}

    static final class InvalidEntryException extends IllegalStateException {
        InvalidEntryException(@NonNull NamespacedKey key) {
            super("无法识别自定义方块标记，保留原数据 " + key);
        }
    }

    static @NonNull NamespacedKey key(int x, int y, int z) {
        return new NamespacedKey("neigeengine", PREFIX + (x & 15) + "/" + y + "/" + (z & 15));
    }

    /** Version, carrier, placement UUID, then the complete definition ID (which can itself contain '|'). */
    record Cell(@NonNull PersistentDataContainer data, @NonNull NamespacedKey key) {
        boolean marked() {
            return data.has(key);
        }

        @Nullable Entry read() {
            if (!marked()) return null;
            if (!data.has(key, PersistentDataType.STRING)) throw new InvalidEntryException(key);
            val raw = data.get(key, PersistentDataType.STRING);
            if (raw == null) throw new InvalidEntryException(key);
            val fields = raw.split("\\|", 4);
            if (fields.length != 4 || !fields[0].equals("1") || !fields[1].equals("STONE")
                || !CustomBlockRules.validId(fields[3])) throw new InvalidEntryException(key);
            final UUID instance;
            try {
                instance = UUID.fromString(fields[2]);
            } catch (IllegalArgumentException invalid) {
                throw new InvalidEntryException(key);
            }
            if (!instance.toString().equals(fields[2])) throw new InvalidEntryException(key);
            return new Entry(fields[3], Material.STONE, instance);
        }

        @Nullable Entry put(@NonNull Material material, @NonNull String definitionId) {
            if (!CustomBlockRules.validId(definitionId)) throw new IllegalArgumentException("Invalid custom block ID");
            if (material != Material.STONE || read() != null) return null;
            val entry = new Entry(definitionId, material, UUID.randomUUID());
            data.set(key, PersistentDataType.STRING, "1|STONE|" + entry.instanceId() + "|" + definitionId);
            return entry;
        }

        boolean remove(@NonNull Entry expected) {
            if (!expected.equals(read())) return false;
            data.remove(key);
            return true;
        }
    }

    static boolean available(@NonNull Block block) {
        return available(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
    }

    private static boolean available(@NonNull World world, int x, int z) {
        return Bukkit.isOwnedByCurrentRegion(world, x, z) && world.isChunkLoaded(x, z);
    }

    void onChange(@NonNull Consumer<Chunk> listener) {
        this.listener = listener;
    }

    void close() {
        index = null;
        listener = null;
    }

    private void warnUnreadable(@NonNull Key key) {
        plugin.getLogger().warning("区块持久数据含无效键，暂停该区块的自定义方块自动展示。世界 "
            + key.world() + " 区块 " + key.x() + "," + key.z());
    }

    /** Read-only identities. Check the actual carrier on this region before including a candidate in a packet. */
    @NonNull List<Placement> candidates(@NonNull Chunk chunk) {
        val current = index;
        val world = chunk.getWorld();
        int x = chunk.getX(), z = chunk.getZ();
        if (current == null || !available(world, x, z)) {
            throw new IllegalStateException("Custom block snapshot requires a loaded, owned chunk");
        }
        val data = chunk.getPersistentDataContainer();
        if (data.isEmpty()) return List.of();
        return current.snapshot(new Key(world.getUID(), x, z), data, world.getMinHeight(), world.getMaxHeight());
    }

    /** External editors must unregister before silently replacing a stone with another stone. */
    static boolean present(@NonNull Chunk chunk, @NonNull Placement candidate) {
        return chunk.getBlock(candidate.x() & 15, candidate.y(), candidate.z() & 15).getType() == Material.STONE;
    }

    private void changed(@NonNull Block block, @Nullable Entry entry) {
        val current = index;
        if (current == null) return;
        val world = block.getWorld();
        val key = new Key(world.getUID(), block.getX() >> 4, block.getZ() >> 4);
        val page = current.changed(key, block.getX(), block.getY(), block.getZ(), entry);
        if (page == null) return;
        try {
            Bukkit.getRegionScheduler().run(plugin, world, key.x(), key.z(), task -> {
                val active = index;
                val notify = listener;
                if (active != null && active.drain(key, page) && notify != null && available(world, key.x(), key.z())) {
                    notify.accept(world.getChunkAt(key.x(), key.z(), false));
                }
            });
        } catch (RuntimeException failure) {
            // A scheduler rejection after persistence must not roll back the event with an orphaned marker.
            current.drain(key, page);
            plugin.getLogger().warning("自定义方块变更通知调度失败 " + key + " " + failure.getClass().getSimpleName());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void unload(@NonNull ChunkUnloadEvent event) {
        val current = index;
        if (current == null) return;
        val chunk = event.getChunk();
        current.unload(new Key(event.getWorld().getUID(), chunk.getX(), chunk.getZ()));
    }

    // Paper may close a whole world without unloading its chunks individually.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloadWorld(@NonNull WorldUnloadEvent event) {
        val current = index;
        if (current != null) current.unloadWorld(event.getWorld().getUID());
    }

    private static @NonNull PersistentDataContainer container(@NonNull Block block) {
        if (!available(block)) throw new IllegalStateException("Custom block access requires a loaded, owned chunk");
        return block.getChunk().getPersistentDataContainer();
    }

    private static @NonNull NamespacedKey key(@NonNull Block block) {
        return key(block.getX(), block.getY(), block.getZ());
    }

    private static @Nullable Entry identity(@NonNull Block block) {
        val data = container(block);
        return data.isEmpty() ? null : new Cell(data, key(block)).read();
    }

    @Nullable Entry get(@NonNull Block block) {
        val entry = identity(block);
        if (entry == null || block.getType() == entry.material()) return entry;
        checkReplacement(block, entry);
        return null;
    }

    @Nullable Entry put(@NonNull Block block, @NonNull String definitionId) {
        val entry = new Cell(container(block), key(block)).put(block.getType(), definitionId);
        if (entry != null) changed(block, entry);
        return entry;
    }

    boolean remove(@NonNull Block block, @NonNull Entry expected) {
        if (!new Cell(container(block), key(block)).remove(expected)) return false;
        changed(block, null);
        return true;
    }

    // Placement and destruction events can still roll back. A silent same-material replacement is not observable.
    void checkReplacement(@NonNull Block block, @NonNull Entry expected) {
        if (!available(block)) return;
        Bukkit.getRegionScheduler().run(plugin, block.getWorld(), block.getX() >> 4, block.getZ() >> 4, task -> {
            if (available(block) && block.getType() != expected.material()) remove(block, expected);
        });
    }

    // Unknown definitions and unreadable markers must be protected too. No need to parse their values.
    private static boolean protectedStone(@NonNull Block block) {
        if (!available(block) || block.getType() != Material.STONE) return false;
        val data = block.getChunk().getPersistentDataContainer();
        return !data.isEmpty() && new Cell(data, key(block)).marked();
    }

    // Player mining goes through BlockBreakEvent and Level.removeBlock, not this Level.destroyBlock event.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void destroy(@NonNull BlockDestroyEvent event) {
        if (protectedStone(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void entityChange(@NonNull EntityChangeBlockEvent event) {
        if (protectedStone(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void extend(@NonNull BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(CustomBlockStore::protectedStone)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void retract(@NonNull BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(CustomBlockStore::protectedStone)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void blockExplosion(@NonNull BlockExplodeEvent event) {
        event.blockList().removeIf(CustomBlockStore::protectedStone);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void entityExplosion(@NonNull EntityExplodeEvent event) {
        event.blockList().removeIf(CustomBlockStore::protectedStone);
    }
}
