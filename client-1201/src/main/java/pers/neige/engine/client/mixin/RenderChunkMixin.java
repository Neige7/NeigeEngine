package pers.neige.engine.client.mixin;

import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.block.BlockMeshMask;

@Mixin(targets = "net.minecraft.client.renderer.chunk.RenderChunk", remap = false)
abstract class RenderChunkMixin {
    @Shadow @Final private @Nullable List<PalettedContainer<BlockState>> f_200442_;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void neigeengine$copy(@NotNull LevelChunk chunk, @NotNull CallbackInfo ci) {
        if (f_200442_ == null) return;
        for (int i = 0; i < f_200442_.size(); i++) {
            var section = f_200442_.get(i);
            if (section != null) BlockMeshMask.apply(chunk, i, section);
        }
    }
}
