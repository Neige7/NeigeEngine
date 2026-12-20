package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@RequiredArgsConstructor
public final class TileSnapshot {
    public final @NonNull BlockPos blockPos;
    public final @NonNull BlockState blockState;

    static @NonNull TileSnapshot capture(@NonNull ClientLevel level, @NonNull BlockPos pos, @NonNull BlockState block) {
        return new TileSnapshot(pos, block);
    }
}
