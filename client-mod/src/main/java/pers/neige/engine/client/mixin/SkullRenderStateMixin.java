package pers.neige.engine.client.mixin;

import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import pers.neige.engine.client.effect.block.SkullModels;

@Mixin(SkullBlockRenderState.class)
abstract class SkullRenderStateMixin implements SkullModels.Holder {
    @Unique private @Nullable SkullModels.Frame neigeengine$model;
    public void neigeengine$frame(@Nullable SkullModels.Frame frame) { neigeengine$model = frame; }
    public @Nullable SkullModels.Frame neigeengine$frame() { return neigeengine$model; }
}
