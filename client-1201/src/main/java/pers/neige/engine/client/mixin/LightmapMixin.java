package pers.neige.engine.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(LightTexture.class)
abstract class LightmapMixin {
    @Redirect(method = "m_109881_", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;m_104805_(F)F"), remap = false)
    private float neigeengine$skyLight(@NotNull ClientLevel level, float partial) {
        return NeigeEngineMod.environment().light(level, partial);
    }
}
