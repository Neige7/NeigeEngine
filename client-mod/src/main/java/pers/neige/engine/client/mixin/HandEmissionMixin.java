package pers.neige.engine.client.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.screen.EntityGlow;

@Mixin(GameRenderer.class)
abstract class HandEmissionMixin {
    @Shadow @Final private Projection hudProjection;

    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void neigeengine$collectHandLight(CallbackInfo callback) {
        EntityGlow.beginHands();
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void neigeengine$drawHandLight(CameraRenderState camera, PlayerRenderState player,
                                            GpuTextureView depth, CallbackInfo callback) {
        EntityGlow.afterHands(camera, hudProjection, depth);
    }
}
