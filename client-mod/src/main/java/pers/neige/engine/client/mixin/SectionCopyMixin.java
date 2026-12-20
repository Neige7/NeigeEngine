package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.block.BlockMeshMask;

@Mixin(SectionCopy.class)
abstract class SectionCopyMixin {
    @Shadow @Final private @Nullable PalettedContainer<BlockState> section;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void neige$maskRenderCopy(@NonNull LevelChunk chunk, int index, @NonNull CallbackInfo callback) {
        if (section != null) BlockMeshMask.apply(chunk, index, section);
    }
}
