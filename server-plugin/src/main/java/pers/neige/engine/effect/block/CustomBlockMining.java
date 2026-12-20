package pers.neige.engine.effect.block;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import pers.neige.engine.platform.ServerAccess;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;
import pers.neige.engine.effect.block.BlockDigProgress.Window;
import pers.neige.engine.effect.block.CustomBlockManager.Batch;
import pers.neige.engine.effect.block.CustomBlockManager.Dig;
import pers.neige.engine.effect.block.CustomBlockRules.Definition;
import pers.neige.engine.manager.GuiActionManager;

/** The client supplies intent. Only the vanilla damage event can start sampling on the player thread. */
@RequiredArgsConstructor
final class CustomBlockMining {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull CustomBlockStore store;
    private final @NonNull GuiActionManager actions;

    void input(@NonNull Batch batch, @NonNull Player player, @NonNull String revision, @NonNull NbtCompound data) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !revision.equals(plugin.getEffects().blockSpeedRevision(player))) return;
        val world = player.getWorld();
        val message = BlockDig.readClient(data, world.getKey().toString());
        if (message == null) return;
        int id = player.getEntityId();
        val current = batch.attempts().get(id);
        if (message.phase() == Phase.HOLD && message.step() == 0) {
            if (current != null && !current.supersededBy(revision, message.attempt())) return;
            if (current != null && current.active()) end(player, current);
            // Do not read a block or schedule work for a coordinate supplied by the client.
            int now = player.getTicksLived();
            val progress = new BlockDigProgress(revision, world.getUID(), message, now);
            batch.attempts().put(id, progress);
            val window = batch.windows().get(id);
            if (window != null && window.blocks(revision, world.getUID(), message.x(), message.y(), message.z(), now)) end(player, progress);
            return;
        }
        if (current == null || !current.matches(revision, world.getUID(), message)) return;
        switch (message.phase()) {
            case ABORT -> {
                val window = batch.windows().get(id);
                if (window != null && window.matches(revision, world.getUID(), message.x(), message.y(), message.z())) closeWindow(batch, player);
                end(player, current);
            }
            case HOLD -> current.hold(message.step());
            case FINISH -> current.confirm(message.step());
        }
    }

    boolean start(@NonNull Batch batch, @NonNull Player player, @NonNull Dig dig, @NonNull Definition definition) {
        if (player.getGameMode() != GameMode.SURVIVAL) {
            player.sendActionBar(Component.text("此方块的变速采集仅支持生存模式。"));
            return false;
        }
        val revision = plugin.getEffects().blockSpeedRevision(player);
        if (revision == null) {
            player.sendActionBar(Component.text("此方块需要支持变速采集的 NeigeEngine 客户端，请更新并等待连接完成。"));
            return false;
        }
        int id = player.getEntityId();
        int now = player.getTicksLived();
        val previous = batch.windows().get(id);
        if (previous != null && previous.blocks(revision, dig.world(), dig.x(), dig.y(), dig.z(), now)) return false;
        val progress = batch.attempts().get(id);
        if (progress != null && progress.canStart(revision, dig.world(), dig.x(), dig.y(), dig.z(), dig.instance(), now)) {
            return begin(batch, player, dig, definition, progress);
        }
        if (progress != null) end(player, progress);
        // Velocity queues registered plugin messages on the event loop. The vanilla packet may arrive first.
        val window = new Window(revision, dig.world(), dig.x(), dig.y(), dig.z(), now, false);
        batch.windows().put(id, window);
        return player.getScheduler().runAtFixedRate(plugin, task -> {
            if (batch.windows().get(id) != window) {
                task.cancel();
                return;
            }
            try {
                val manager = plugin.getCustomBlocks();
                int tick = player.getTicksLived();
                if (manager != null && manager.current(batch) && revision.equals(plugin.getEffects().blockSpeedRevision(player))
                    && target(player, dig, definition) != null && batch.windows().get(id) == window && manager.current(batch)) {
                    val received = batch.attempts().get(id);
                    // A HOLD received after the last on-time poll still belongs to this window.
                    if (received != null && received.arrivedDuring(window)
                        && received.canStart(revision, dig.world(), dig.x(), dig.y(), dig.z(), dig.instance(), tick)) {
                        if (begin(batch, player, dig, definition, received)) batch.windows().remove(id, window);
                        else stop(batch, player);
                        task.cancel();
                        return;
                    }
                    if (!window.expired(tick)) return;
                    player.sendActionBar(Component.text("未收到此方块的采集确认，请检查区块同步数量上限或重新起手。"));
                }
            } catch (RuntimeException failure) {
                plugin.getLogger().warning("变速采集起手失败，已停止本次采集。" + failure.getClass().getSimpleName());
            }
            task.cancel();
            if (batch.windows().get(id) == window) stop(batch, player);
        }, () -> batch.windows().remove(id, window), 1L, 1L) != null;
    }

    private boolean begin(@NonNull Batch batch, @NonNull Player player, @NonNull Dig dig, @NonNull Definition definition,
                          @NonNull BlockDigProgress progress) {
        int id = player.getEntityId();
        if (!plugin.getEffects().sendBlockProgress(player, progress.revision, progress.start().data())) return false;
        return player.getScheduler().runAtFixedRate(plugin, task -> {
            try {
                if (tick(batch, player, progress, dig, definition)) return;
            } catch (RuntimeException failure) {
                plugin.getLogger().warning("变速采集失败，已停止本次采集。" + failure.getClass().getSimpleName());
            }
            task.cancel();
            end(player, progress);
        }, () -> batch.attempts().remove(id, progress), 1L, 1L) != null;
    }

    private boolean tick(@NonNull Batch batch, @NonNull Player player, @NonNull BlockDigProgress progress,
                         @NonNull Dig dig, @NonNull Definition definition) {
        int id = player.getEntityId();
        val manager = plugin.getCustomBlocks();
        if (!progress.active() || manager == null || !manager.current(batch) || batch.attempts().get(id) != progress
            || !progress.revision.equals(plugin.getEffects().blockSpeedRevision(player))
            || !progress.confirmed() && progress.timedOut()) return false;
        val block = target(player, dig, definition);
        if (block == null || !progress.active() || !manager.current(batch)) return false;
        if (progress.confirmed()) {
            // Only this synchronous call can spend the authorization. A stray vanilla STOP has none.
            if (!batch.begin(id, dig, ServerAccess.delayed(player), true)) return false;
            try {
                player.breakBlock(block);
            } finally {
                batch.digging().remove(id, dig);
            }
            return false;
        }
        if (progress.ready()) return true;
        float speed = block.getBreakSpeed(player);
        if (!Float.isFinite(speed) || speed <= 0) return false;
        val sample = progress.sample(speed, definition.speedMultiplier());
        return sample == null || plugin.getEffects().sendBlockProgress(player, progress.revision, sample.data());
    }

    private @Nullable Block target(@NonNull Player player, @NonNull Dig dig, @NonNull Definition definition) {
        if (!player.isOnline() || player.isDead() || player.getGameMode() != GameMode.SURVIVAL) return null;
        val world = player.getWorld();
        int cx = dig.x() >> 4, cz = dig.z() >> 4;
        // Match the Folia dig packet's ownership radius. Never fetch an unloaded chunk.
        if (!world.getUID().equals(dig.world()) || !Bukkit.isOwnedByCurrentRegion(world, cx, cz, 8)
            || !world.isChunkLoaded(cx, cz) || !ServerAccess.sent(player, Chunk.getChunkKey(cx, cz))) return null;
        if (ServerAccess.delayed(player) || !ServerAccess.canDig(player, dig.x(), dig.y(), dig.z(), true)) return null;
        val block = world.getBlockAt(dig.x(), dig.y(), dig.z());
        val entry = store.get(block);
        val inventory = player.getInventory();
        if (entry == null || !definition.id().equals(entry.definitionId())
            || !dig.matches(entry.instanceId(), inventory.getHeldItemSlot(), inventory.getItemInMainHand(), null)) return null;
        // The tool is unchanged. Re-evaluate only the player-dependent condition between start and settlement.
        val condition = definition.breakCondition();
        return condition == null || condition.allows(player, actions) ? block : null;
    }

    void stop(@NonNull Batch batch, @NonNull Player player) {
        closeWindow(batch, player);
        val progress = batch.attempts().get(player.getEntityId());
        if (progress != null) end(player, progress);
    }

    boolean stopAt(@NonNull Batch batch, @NonNull Player player, @NonNull Block block) {
        val window = batch.windows().get(player.getEntityId());
        boolean waiting = window != null && !window.closed()
            && window.targets(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        if (waiting) closeWindow(batch, player);
        val progress = batch.attempts().get(player.getEntityId());
        if (progress == null || !progress.targets(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ())) return waiting;
        boolean active = progress.active();
        end(player, progress);
        return active || waiting;
    }

    void closeWindow(@NonNull Batch batch, @NonNull Player player) {
        int id = player.getEntityId();
        val window = batch.windows().get(id);
        if (window != null && !window.closed()) batch.windows().replace(id, window, window.close(player.getTicksLived()));
    }

    void reject(@NonNull Batch batch, @NonNull Player player, @NonNull Block block) {
        val revision = plugin.getEffects().blockSpeedRevision(player);
        if (revision == null) return;
        int id = player.getEntityId(), now = player.getTicksLived();
        val previous = batch.windows().get(id);
        val world = block.getWorld().getUID();
        if (previous != null && previous.blocks(revision, world, block.getX(), block.getY(), block.getZ(), now)) return;
        batch.windows().put(id, new Window(revision, world, block.getX(), block.getY(), block.getZ(), now, true));
    }

    private void end(@NonNull Player player, @NonNull BlockDigProgress progress) {
        // Keep the last attempt number until quit or a new batch, even after an abort.
        val packet = progress.end();
        if (packet != null) plugin.getEffects().sendBlockProgress(player, progress.revision, packet.data());
    }
}
