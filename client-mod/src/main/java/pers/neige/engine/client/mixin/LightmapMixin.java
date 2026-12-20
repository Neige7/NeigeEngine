package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapMixin {
    @Inject(method = "extract", at = @At("TAIL"), require = 0)
    private void neigeengine$light(@NonNull LightmapRenderState state, float partial, @NonNull CallbackInfo callback) {
        NeigeEngineMod.environment().light(state);
    }
}
