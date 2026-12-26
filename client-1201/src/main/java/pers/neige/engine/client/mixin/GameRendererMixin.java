package pers.neige.engine.client.mixin;

import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.effect.screen.EntityGlow;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "m_109120_", at = @At("HEAD"), remap = false)
    private void neigeengine$beginHands(CallbackInfo ci) { EntityGlow.beginHands(); }

    @Inject(method = "m_109120_", at = @At("RETURN"), remap = false)
    private void neigeengine$endHands(CallbackInfo ci) { EntityGlow.afterHands(); }

    @Inject(method = "m_109089_", at = @At("HEAD"), remap = false)
    private void neigeengine$start(@NotNull CallbackInfo ci) { NeigeEngineMod.environment().rendering(true); }

    @Inject(method = "m_109089_", at = @At("RETURN"), remap = false)
    private void neigeengine$end(@NotNull CallbackInfo ci) { NeigeEngineMod.environment().rendering(false); }
}
