package pers.neige.engine.client.mixin;

import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.platform.WorldFrame;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "m_91393_", at = @At("HEAD"), remap = false)
    private void neigeengine$shutdown(@NotNull CallbackInfo ci) {
        var effects = WorldFrame.effects();
        if (effects != null) effects.shutdown();
        pers.neige.engine.client.effect.screen.EntityGlow.close();
    }
}
