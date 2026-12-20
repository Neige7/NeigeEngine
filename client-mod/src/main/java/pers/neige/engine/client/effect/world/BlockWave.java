package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import pers.neige.engine.common.nbt.NbtCompound;

final class BlockWave extends WorldMotion {
    private record Tile(@NonNull MovingBlockRenderState state, double distance, float axisX, float axisZ) {}
    private record Raised(@NonNull Tile tile, float height, float angle) {}
    private final @NonNull List<Tile> tiles = new ArrayList<>();
    private final @NonNull WaveProfile wave;

    BlockWave(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request, int duration) {
        super(id, preset, freeze(request), duration);
        wave = new WaveProfile(preset);
        val center = BlockPos.containing(origin.add(offset));
        int depth = Math.clamp(preset.getInt("ground-search", 8), 1, 16);
        int radius = wave.radius();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                double distance = Math.hypot(x, z);
                if (distance > radius) continue;
                val tile = surface(center.offset(x, 0, z), depth);
                if (tile == null) continue;
                float scale = distance == 0 ? 0 : (float) (1 / distance);
                tiles.add(new Tile(tile, distance, z * scale, -x * scale));
            }
        }
        if (tiles.isEmpty()) throw new IllegalArgumentException("No loaded surface");
    }

    // Follow an entity only at the instant of impact. Propagation stays rooted in the terrain.
    private static @NonNull NbtCompound freeze(@NonNull NbtCompound request) {
        if (!request.contains("target")) return request;
        val entity = pers.neige.engine.client.platform.ClientAccess.entity(Minecraft.getInstance().level, UUID.fromString(request.getString("target", "")));
        if (entity == null || !entity.isAlive() || entity.isInvisible()) throw new IllegalArgumentException("No impact target");
        return new NbtCompound().putDouble("x", entity.getX()).putDouble("y", entity.getY()).putDouble("z", entity.getZ());
    }

    private @Nullable MovingBlockRenderState surface(@NonNull BlockPos start, int depth) {
        val chunk = WorldEffects.loaded(level, start);
        if (chunk == null) return null;
        for (int i = 0; i <= depth; i++) {
            val pos = start.below(i);
            if (!level.isInWorldBounds(pos)) continue;
            val block = chunk.getBlockState(pos);
            if (block.isAir() || block.getCollisionShape(level, pos).isEmpty()) continue;
            if (block.getRenderShape() != RenderShape.MODEL || block.hasBlockEntity() || !block.getFluidState().isEmpty()
                || !block.isCollisionShapeFullBlock(level, pos)
                || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return null;
            return TileSnapshot.capture(level, pos, block);
        }
        return null;
    }

    @Override boolean update() {
        if (!super.update() || age >= wave.travel() + wave.lift()) return false;
        tiles.removeIf(tile -> {
            val chunk = WorldEffects.loaded(level, tile.state.blockPos);
            return chunk == null || chunk.getBlockState(tile.state.blockPos) != tile.state.blockState;
        });
        return !tiles.isEmpty();
    }

    @Override @Nullable Draw snapshot(@NonNull Vec3 position, @NonNull Vec3 camera, float tick) {
        val raised = new ArrayList<Raised>();
        for (val tile : tiles) {
            float arc = wave.arc(tile.distance, tick);
            if (arc > 0) raised.add(new Raised(tile, arc * wave.height(), arc * wave.tilt()));
        }
        val output = metrics;
        return event -> {
            val stack = event.getPoseStack();
            val view = event.getLevelRenderState().cameraRenderState.pos;
            for (val block : raised) {
                val tile = block.tile;
                val pos = tile.state.blockPos;
                stack.pushPose();
                try {
                    stack.translate(pos.getX() + 0.5 - view.x, pos.getY() + 0.5 + block.height - view.y, pos.getZ() + 0.5 - view.z);
                    if (tile.distance > 0) stack.rotate(new Quaternionf().rotationAxis(block.angle, tile.axisX, 0, tile.axisZ));
                    stack.translate(-0.5, -0.5, -0.5);
                    event.getSubmitNodeCollector().submitMovingBlock(stack, tile.state, 0);
                } finally {
                    stack.popPose();
                }
            }
            output.liftedBlocks = raised.size();
            if (raised.isEmpty()) return;
            output.submitted += raised.size();
            output.lastPosition = position;
            output.time = tick / 20;
            output.frames++;
        };
    }

    @Override void describe(@NonNull JsonObject state) {
        state.addProperty("blocks", tiles.size());
        state.addProperty("lifted-blocks", metrics.liftedBlocks);
    }
}
