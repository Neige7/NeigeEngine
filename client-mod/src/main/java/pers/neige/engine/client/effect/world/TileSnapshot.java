package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

final class TileSnapshot {
    private TileSnapshot() {}
    static @NonNull MovingBlockRenderState capture(@NonNull ClientLevel level, @NonNull BlockPos pos, @NonNull BlockState block) {
        val state = new MovingBlockRenderState();
        state.blockState = block;
        state.blockPos = state.randomSeedPos = pos;
        state.biome = level.getBiome(pos);
        state.cardinalLighting = level.cardinalLighting();
        state.lightEngine = level.getLightEngine();
        state.modelData = level.getModelData(pos);
        return state;
    }
}
