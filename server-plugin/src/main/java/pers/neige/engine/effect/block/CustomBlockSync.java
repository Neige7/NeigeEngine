package pers.neige.engine.effect.block;

import pers.neige.engine.platform.ServerAccess;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.common.network.BlockModelSnapshot.Entry;
import pers.neige.engine.common.network.BlockSpeedSnapshot;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.effect.block.CustomBlockIndex.Key;
import pers.neige.engine.effect.block.CustomBlockStore.Placement;

/** One block catalog. Read placements only on the chunk owner, send only on the viewer's owner. */
@RequiredArgsConstructor
public final class CustomBlockSync {
    // Local selection flags, independent of either protocol capability word.
    static final int FULL = 1, OVERLAY = 2, SPEED = 4;
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull CustomBlockStore store;
    private final @NonNull CustomBlockRules rules;
    public final @NonNull NbtCompound presets;
    private final @NonNull AtomicLong sequence;
    public final int channels;
    private final @NonNull Set<Key> warned = new HashSet<>();

    static @Nullable CustomBlockSync create(@NonNull NeigeEnginePlugin plugin, @NonNull CustomBlockStore store,
                                            @NonNull CustomBlockRules rules, @NonNull NbtCompound presets,
                                            @NonNull AtomicLong sequence) {
        int channels = configured(rules);
        return channels == 0 ? null : new CustomBlockSync(plugin, store, rules, presets, sequence, channels);
    }

    static int configured(@NonNull CustomBlockRules rules) {
        int channels = 0;
        for (val definition : rules.definitions().values()) {
            if (definition.model() != null) channels |= definition.replace() ? FULL : FULL | OVERLAY;
            if (definition.speedMultiplier() != 1.0) channels |= SPEED;
        }
        return channels;
    }

    /** Tied to one effect-data revision. Only queued cross-region work touches pending off the player thread. */
    @RequiredArgsConstructor
    public static final class View {
        public final @NonNull String revision;
        final int channels;
        private final @NonNull Map<Key, Long> pending = new ConcurrentHashMap<>();
        private final @NonNull Map<Long, Integer> shown = new HashMap<>();
        private @Nullable UUID world;
        private int additions;

        public static @Nullable View create(@NonNull ClientLink link, int extra, @NonNull String revision, int configured) {
            if (!link.ready()) return null;
            int accepted = ClientCapabilities.supportsExtra(extra, ClientCapabilities.CUSTOM_BLOCK_SPEED) ? SPEED : 0;
            if (link.supports(ClientCapabilities.ITEM_MODELS)
                && ClientCapabilities.supportsExtra(extra, ClientCapabilities.CUSTOM_BLOCK_MODELS)) {
                accepted |= link.supports(ClientCapabilities.BLOCK_REPLACEMENT) ? FULL : OVERLAY;
            }
            accepted &= configured;
            return accepted == 0 ? null : new View(revision, accepted);
        }

        public @Nullable String speedRevision() {
            return (channels & SPEED) == 0 ? null : revision;
        }

        public @Nullable NbtCompound dig(@NonNull GuiPacket packet) throws IOException {
            if ((channels & SPEED) == 0 || !"effects".equals(packet.guiId()) || !"block-dig".equals(packet.kind())) return null;
            val data = packet.tag();
            val supplied = data.get("revision");
            return supplied != null && revision.equals(supplied.value()) ? data : null;
        }

        boolean needsClear(@NonNull UUID world, long key) {
            return world.equals(this.world) && shown.containsKey(key);
        }

        // All publications for the same position originate on its chunk owner, in capture order.
        boolean publish(@NonNull Key key, long sequence, boolean local) {
            if (local) pending.remove(key);
            else pending.put(key, sequence);
            return local;
        }

        boolean take(@NonNull Key key, long sequence) {
            return pending.remove(key, sequence);
        }

        int display(@NonNull UUID world, long key, int nonempty, @NonNull LongPredicate sent) {
            if (!sent.test(key)) return 0;
            if (!world.equals(this.world)) {
                shown.clear();
                this.world = world;
                additions = 0;
            }
            int current = nonempty & channels;
            val previous = current == 0 ? shown.remove(key) : shown.put(key, current);
            // Do not subscribe to PlayerChunkUnloadEvent. Prune only after visiting new populated chunks.
            if (current != 0 && previous == null && ++additions >= Math.max(64, shown.size() / 2)) {
                shown.keySet().removeIf(chunk -> !sent.test(chunk));
                additions = 0;
            }
            // Resend current entries and withdraw a previously sent stream exactly once.
            return current | (previous == null ? 0 : previous);
        }
    }

    private boolean active() {
        val manager = plugin.getCustomBlocks();
        return plugin.isEnabled() && manager != null && manager.current(this);
    }

    void ready(@NonNull Player player) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !player.isOnline() || !active()) return;
        val view = plugin.getEffects().blockView(player, presets);
        if (view == null) return;
        val world = player.getWorld();
        val deferred = new ArrayList<Long>();
        for (val chunk : ServerAccess.sentChunks(player)) {
            if (!BlockModelSnapshot.validChunk(chunk.getX(), chunk.getZ())) continue;
            if (Bukkit.isOwnedByCurrentRegion(world, chunk.getX(), chunk.getZ())) initial(player, view, chunk);
            else deferred.add(chunk.getChunkKey());
        }
        if (!deferred.isEmpty()) player.getScheduler().run(plugin, task -> {
            if (!player.isOnline() || player.getWorld() != world || !active()
                || plugin.getEffects().blockView(player, presets) != view) return;
            for (long key : deferred) {
                if (!ServerAccess.sent(player, key)) continue;
                int x = (int) key, z = (int) (key >> 32);
                if (Bukkit.isOwnedByCurrentRegion(world, x, z)) initial(player, view, world.getChunkAt(x, z, false));
                else Bukkit.getRegionScheduler().run(plugin, world, x, z, ignored -> {
                    if (active() && world.isChunkLoaded(x, z)) initial(player, view, world.getChunkAt(x, z, false));
                });
            }
        }, null);
    }

    void sent(@NonNull Player player, @NonNull Chunk chunk) {
        // Paper and Folia fire this after the vanilla packet, with both the viewer and chunk on this thread.
        if (!Bukkit.isOwnedByCurrentRegion(player) || !active() || !BlockModelSnapshot.validChunk(chunk.getX(), chunk.getZ())) return;
        val view = plugin.getEffects().blockView(player, presets);
        if (view != null) initial(player, view, chunk);
    }

    private void initial(@NonNull Player player, @NonNull View view, @NonNull Chunk chunk) {
        if (!Bukkit.isOwnedByCurrentRegion(chunk.getWorld(), chunk.getX(), chunk.getZ()) || !chunk.isLoaded()) return;
        val placed = store.candidates(chunk);
        if (placed.isEmpty() && view.pending.isEmpty() && Bukkit.isOwnedByCurrentRegion(player)
            && !view.needsClear(chunk.getWorld().getUID(), chunk.getChunkKey())) return;
        dispatch(player, view, capture(chunk, placed, view.channels));
    }

    private record Viewer(@NonNull Player player, @NonNull View view) {}

    void changed(@NonNull Chunk chunk) {
        if (!active() || !BlockModelSnapshot.validChunk(chunk.getX(), chunk.getZ())) return;
        val viewers = new ArrayList<Viewer>();
        int requested = 0;
        for (val player : ServerAccess.viewers(chunk)) {
            val view = plugin.getEffects().blockView(player, presets);
            if (view == null) continue;
            viewers.add(new Viewer(player, view));
            requested |= view.channels;
        }
        if (viewers.isEmpty()) return;
        val captured = capture(chunk, store.candidates(chunk), requested);
        for (val viewer : viewers) dispatch(viewer.player, viewer.view, captured);
    }

    /** Both streams represent the same chunk state. A newer capture supersedes both queued updates. */
    private record Capture(@NonNull Key key, long sequence, @Nullable BlockModelSnapshot full,
                           @Nullable BlockModelSnapshot overlay, @Nullable BlockSpeedSnapshot speed) {
        int nonempty() {
            int present = 0;
            if (full != null && !full.entries().isEmpty()) present |= FULL;
            if (overlay != null && !overlay.entries().isEmpty()) present |= OVERLAY;
            if (speed != null && !speed.entries().isEmpty()) present |= SPEED;
            return present;
        }
    }

    private @NonNull Capture capture(@NonNull Chunk chunk, @NonNull List<Placement> placed, int requested) {
        val dimension = chunk.getWorld().getKey().toString();
        if ((requested & SPEED) != 0 && !BlockSpeedSnapshot.validDimension(dimension)) requested &= ~SPEED;
        val selected = entries(placed, rules, requested, p -> CustomBlockStore.present(chunk, p));
        int x = chunk.getX(), z = chunk.getZ();
        val key = new Key(chunk.getWorld().getUID(), x, z);
        if (selected.overflow) warnOverflow(key);
        long serial = sequence.incrementAndGet();
        return new Capture(key, serial,
            (requested & FULL) == 0 ? null : new BlockModelSnapshot(dimension, x, z, serial, selected.full),
            (requested & OVERLAY) == 0 ? null : new BlockModelSnapshot(dimension, x, z, serial, selected.overlay),
            (requested & SPEED) == 0 ? null : new BlockSpeedSnapshot(dimension, x, z, serial, selected.speed));
    }

    private void warnOverflow(@NonNull Key key) {
        synchronized (warned) {
            if (warned.size() >= 16 || !warned.add(key)) return;
        }
        plugin.getLogger().warning("区块 " + key + " 变速石头超过 " + BlockSpeedSnapshot.MAX_ENTRIES
            + " 个，超出部分未同步，生存模式无法采集。请分散放置。每批配置最多提示 16 个区块。");
    }

    record Selection(@NonNull List<Entry> full, @NonNull List<Entry> overlay,
                     @NonNull List<BlockSpeedSnapshot.Entry> speed, boolean overflow) {
        private static final @NonNull Selection EMPTY = new Selection(List.of(), List.of(), List.of(), false);
    }

    static @NonNull Selection entries(@NonNull List<Placement> placed, @NonNull CustomBlockRules rules,
                                      int requested, @NonNull Predicate<Placement> present) {
        if (placed.isEmpty() || rules.definitions().isEmpty() || requested == 0) return Selection.EMPTY;
        boolean needFull = (requested & FULL) != 0, needOverlay = (requested & OVERLAY) != 0;
        boolean needSpeed = (requested & SPEED) != 0, overflow = false;
        List<Entry> full = needFull ? new ArrayList<>() : List.of();
        List<Entry> overlay = needOverlay ? new ArrayList<>() : List.of();
        List<BlockSpeedSnapshot.Entry> speed = needSpeed ? new ArrayList<>() : List.of();
        Set<UUID> fullIds = needFull ? new HashSet<>() : Set.of();
        Set<UUID> overlayIds = needOverlay ? new HashSet<>() : Set.of();
        Set<UUID> speedIds = needSpeed ? new HashSet<>() : Set.of();
        for (val block : placed) {
            val definition = rules.get(block.definitionId());
            if (definition == null) continue;
            val id = block.instanceId();
            boolean includeFull = needFull && definition.model() != null && !fullIds.contains(id);
            boolean includeOverlay = needOverlay && definition.model() != null && !definition.replace() && !overlayIds.contains(id);
            boolean includeSpeed = needSpeed && definition.speedMultiplier() != 1.0 && !speedIds.contains(id);
            // A stale carrier must not reserve an ID or prevent an eligible later placement from filling the slot.
            if ((!includeFull && !includeOverlay && !includeSpeed) || !present.test(block)) continue;
            if (includeSpeed) {
                if (speed.size() == BlockSpeedSnapshot.MAX_ENTRIES) {
                    overflow = true;
                    needSpeed = false;
                } else {
                    speed.add(new BlockSpeedSnapshot.Entry(block.x(), block.y(), block.z(), id));
                    speedIds.add(id);
                }
            }
            if (includeFull || includeOverlay) {
                val entry = new Entry(block.x(), block.y(), block.z(), id, definition.model(), definition.replace());
                if (includeFull) {
                    full.add(entry);
                    fullIds.add(id);
                    needFull = full.size() < BlockModelSnapshot.MAX_ENTRIES;
                }
                if (includeOverlay) {
                    overlay.add(entry);
                    overlayIds.add(id);
                    needOverlay = overlay.size() < BlockModelSnapshot.MAX_ENTRIES;
                }
            }
            if (!needFull && !needOverlay && !needSpeed) break;
        }
        return new Selection(full, overlay, speed, overflow);
    }

    private void dispatch(@NonNull Player player, @NonNull View view, @NonNull Capture capture) {
        val key = capture.key;
        long serial = capture.sequence;
        if (view.publish(key, serial, Bukkit.isOwnedByCurrentRegion(player))) {
            send(player, view, capture);
            return;
        }
        if (!player.getScheduler().execute(plugin, () -> {
            if (view.take(key, serial)) send(player, view, capture);
        }, () -> view.take(key, serial), 1L)) view.take(key, serial);
    }

    private void send(@NonNull Player player, @NonNull View view, @NonNull Capture capture) {
        val key = capture.key;
        if (!Bukkit.isOwnedByCurrentRegion(player) || !player.isOnline() || !active()
            || plugin.getEffects().blockView(player, presets) != view || !player.getWorld().getUID().equals(key.world())) return;
        long packed = Chunk.getChunkKey(key.x(), key.z());
        int send = view.display(key.world(), packed, capture.nonempty(), position -> ServerAccess.sent(player, position));
        if ((send & (FULL | OVERLAY)) != 0) {
            val model = (send & FULL) != 0 ? capture.full : capture.overlay;
            if (model != null) plugin.sendPayload(player, "block-model-snapshot", "effects", model.data().putString("revision", view.revision));
        }
        if ((send & SPEED) != 0 && capture.speed != null) {
            plugin.sendPayload(player, "block-speed-snapshot", "effects", capture.speed.data().putString("revision", view.revision));
        }
    }
}
