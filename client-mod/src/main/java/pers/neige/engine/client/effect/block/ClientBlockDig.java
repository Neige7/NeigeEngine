package pers.neige.engine.client.effect.block;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.util.TriState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;
import pers.neige.engine.common.network.BlockSpeedSnapshot;

/** Client-thread adapter for server-timed mining. Never changes a player attribute or a block state. */
public final class ClientBlockDig {
    private final @NonNull BlockSpeedIndex<LevelChunk> index = new BlockSpeedIndex<>();
    private @NonNull String revision = "";
    private long sequence;
    private @Nullable BlockDigAttempt attempt;
    private @NonNull BlockPos target = BlockPos.ZERO;
    private @Nullable LevelChunk owner;
    private @Nullable BlockPos blocked;
    private @NonNull ItemStack tool = ItemStack.EMPTY;
    private int slot;

    public void register() {
        val bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOW, this::speed);
        bus.addListener(EventPriority.LOW, this::click);
        bus.addListener(this::attack);
        // A release and a new press can both arrive before the next client tick.
        bus.addListener((InputEvent.Key event) -> {
            if (event.getAction() != InputConstants.RELEASE || blocked == null && !active()) return;
            val mc = Minecraft.getInstance();
            if (mc.options.keyAttack.matches(event.getKeyEvent())) released(mc);
        });
        bus.addListener((InputEvent.MouseButton.Post event) -> {
            if (event.getAction() != InputConstants.RELEASE || blocked == null && !active()) return;
            val mc = Minecraft.getInstance();
            if (mc.options.keyAttack.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) released(mc);
        });
    }

    private boolean active() { return attempt != null && attempt.active(); }

    private static @Nullable LevelChunk loaded(@NonNull ClientLevel level, int x, int z) {
        return level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
    }

    private @Nullable UUID instance(@NonNull ClientLevel level, @NonNull BlockPos pos, @Nullable LevelChunk chunk) {
        if (chunk == null || !chunk.getBlockState(pos).is(Blocks.STONE)) return null;
        return index.find(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(), chunk);
    }

    private boolean current(@NonNull ClientLevel level) {
        return owner != null && owner == loaded(level, target.getX() >> 4, target.getZ() >> 4)
            && attempt.initial.instanceId().equals(instance(level, target, owner));
    }

    public void receive(@NonNull String kind, @NonNull String session, @NonNull NbtCompound data) {
        val mc = Minecraft.getInstance();
        val level = mc.level;
        if (level == null || mc.player == null) return;
        val dimension = level.dimension().identifier().toString();
        if (kind.equals("block-speed-snapshot")) {
            val packet = BlockSpeedSnapshot.read(data, dimension);
            if (packet == null) return;
            for (val entry : packet.entries()) {
                if (!level.isInWorldBounds(new BlockPos(entry.x(), entry.y(), entry.z()))) return;
            }
            if (!index.accept(packet, loaded(level, packet.chunkX(), packet.chunkZ()))) return;
            revision = session;
            if (active() && !attempt.finishing() && !current(level)) abort(mc, true);
            return;
        }
        if (!active()) return;
        val reply = BlockDig.readServer(data, dimension);
        if (reply == null || !attempt.accept(reply)) return;
        if (reply.phase() == Phase.END) release(mc, true);
        else if (!current(level)) abort(mc, true);
        else if (reply.phase() != Phase.START) level.destroyBlockProgress(mc.player.getId(), target, attempt.stage(true));
    }

    private void send(@NonNull Minecraft mc, @Nullable BlockDig message) {
        if (message == null || mc.player == null) return;
        // The first HOLD must precede the vanilla START sent by the caller of LeftClickBlock.
        val data = message.data().putString("revision", revision);
        mc.player.connection.send(new ServerboundCustomPayloadPacket(
            new GuiActionPayload("block-dig", "effects", NbtCodec.encode(data))));
    }

    private void speed(@NonNull PlayerEvent.BreakSpeed event) {
        if (index.size() == 0 || !event.getState().is(Blocks.STONE)) return;
        val mc = Minecraft.getInstance();
        val pos = event.getPosition().orElse(null);
        if (pos == null || mc.player != event.getEntity() || mc.level == null || mc.gameMode == null
            || mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return;
        // The initial prediction checks for instant break before the first CLIENT_HOLD.
        if (instance(mc.level, pos, loaded(mc.level, pos.getX() >> 4, pos.getZ() >> 4)) != null) event.setNewSpeed(0);
    }

    private void click(@NonNull LeftClickBlock event) {
        if (index.size() == 0 && !active()) return;
        val mc = Minecraft.getInstance();
        if (mc.player != event.getEntity() || mc.level == null || mc.gameMode == null) return;
        val pos = event.getPos();
        if (event.getAction() == LeftClickBlock.Action.START) {
            // Vanilla may start on the next block after the world update but before END.
            // Clear the old crack without cancelling a FINISH already sent to the server.
            if (active()) {
                if (attempt.finishing()) release(mc, false);
                else abort(mc, false);
            }
            val chunk = loaded(mc.level, pos.getX() >> 4, pos.getZ() >> 4);
            val id = instance(mc.level, pos, chunk);
            if (id == null) return;
            if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL) {
                // Creative still sends vanilla START. Only the server knows if this is a zero-speed stone.
                event.setCanceled(true);
                blocked = pos.immutable();
                return;
            }
            if (event.getUseItem().isFalse()) return;
            target = pos.immutable();
            owner = chunk;
            slot = mc.player.getInventory().getSelectedSlot();
            tool = mc.player.getMainHandItem().copy();
            attempt = new BlockDigAttempt(new BlockDig(mc.level.dimension().identifier().toString(),
                pos.getX(), pos.getY(), pos.getZ(), id, ++sequence, 0, Phase.HOLD, 0));
            send(mc, attempt.initial);
        } else if (event.getAction() == LeftClickBlock.Action.CLIENT_HOLD) {
            if (active() && target.equals(pos)) {
                // This event runs after incrementing vanilla progress but before STOP and local removal.
                event.setUseItem(TriState.FALSE);
                if (attempt.finishing()) return;
                if (held(mc)) send(mc, attempt.held());
                else abort(mc, true);
            } else if (instance(mc.level, pos, loaded(mc.level, pos.getX() >> 4, pos.getZ() >> 4)) != null) {
                // A registration arrived during a vanilla dig. Never invent an initial HOLD mid-press.
                event.setUseItem(TriState.FALSE);
                mc.gameMode.stopDestroyBlock();
                blocked = pos.immutable();
            }
        }
    }

    private static boolean aimed(@NonNull Minecraft mc, @NonNull BlockPos pos) {
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && pos.equals(hit.getBlockPos());
    }

    private boolean sameTool(@NonNull Minecraft mc) {
        return mc.player != null && mc.player.getInventory().getSelectedSlot() == slot
            && ItemStack.isSameItemSameComponents(tool, mc.player.getMainHandItem());
    }

    private boolean held(@NonNull Minecraft mc) {
        return mc.gameMode != null && mc.level != null && mc.gameMode.isDestroying()
            && mc.gameMode.getPlayerMode() == GameType.SURVIVAL && mc.options.keyAttack.isDown()
            && mc.gui.screen() == null && mc.gui.overlay() == null && aimed(mc, target)
            && sameTool(mc) && !mc.player.isUsingItem() && current(mc.level);
    }

    private void attack(@NonNull InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || blocked == null && !active()) return;
        val mc = Minecraft.getInstance();
        if (active() && aimed(mc, target) && !attempt.finishing() && !sameTool(mc)) abort(mc, true);
        if (blocked == null) return;
        if (aimed(mc, blocked)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        } else blocked = null;
    }

    private void abort(@NonNull Minecraft mc, boolean stop) {
        send(mc, attempt.abort());
        release(mc, stop);
    }

    private void released(@NonNull Minecraft mc) {
        if (active()) {
            if (attempt.finishing()) release(mc, true);
            else abort(mc, true);
        }
        blocked = null;
    }

    private void release(@NonNull Minecraft mc, boolean stop) {
        // The level removes cracks by breaker ID. A stale reply must never clear another press.
        if (mc.player != null && mc.level != null && owner != null && owner.getLevel() == mc.level) {
            mc.level.destroyBlockProgress(mc.player.getId(), target, attempt.stage(false));
            if (stop && mc.gameMode != null && mc.gameMode.isDestroying()) mc.gameMode.stopDestroyBlock();
        }
        if (stop && mc.options.keyAttack.isDown()) blocked = target;
        owner = null;
        tool = ItemStack.EMPTY;
    }

    public void tick(@NonNull Minecraft mc) {
        if (blocked != null && (!mc.options.keyAttack.isDown() || !aimed(mc, blocked))) blocked = null;
        if (index.size() != 0) index.checkOwners(chunk -> mc.level != null && chunk.getLevel() == mc.level
            && loaded(mc.level, chunk.getPos().x(), chunk.getPos().z()) == chunk);
        if (!active()) return;
        if (attempt.expired() || !attempt.finishing() && !held(mc)) abort(mc, true);
        else if (attempt.finishing() && owner != null && !held(mc)) {
            // The block change can precede END. Drop the local crack and keep the matching receipt pending.
            release(mc, false);
        }
    }

    public void unload(@NonNull LevelChunk chunk) {
        val pos = chunk.getPos();
        index.unload(chunk.getLevel().dimension().identifier().toString(), pos.x(), pos.z(), chunk);
        if (owner == chunk && active()) abort(Minecraft.getInstance(), true);
    }

    public void clear(boolean newRevision, boolean reload) {
        if (active()) release(Minecraft.getInstance(), reload);
        attempt = null;
        if (!reload) blocked = null;
        index.clear(newRevision);
        revision = "";
    }

    public @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("registrations", index.size());
        state.addProperty("active", active());
        if (attempt == null) {
            state.addProperty("phase", "idle");
            state.addProperty("attempt", 0L);
            state.addProperty("instance-id", "");
            state.addProperty("step", 0);
            state.addProperty("progress", 0d);
            state.addProperty("stage", -1);
            state.addProperty("max-stage", -1);
        } else attempt.describe(state);
        return state;
    }
}
