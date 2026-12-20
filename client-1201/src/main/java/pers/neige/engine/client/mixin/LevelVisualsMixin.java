package pers.neige.engine.client.mixin;

import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import pers.neige.engine.client.NeigeEngineMod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.common.network.EnvironmentPreset.Weather;

@Mixin(Level.class)
abstract class LevelVisualsMixin {
    @Inject(method = "m_46722_", at = @At("HEAD"), cancellable = true, remap = false)
    private void neigeengine$rain(float partial, @NotNull CallbackInfoReturnable<Float> ci) {
        if (!((Object) this instanceof ClientLevel level)) return;
        var weather = NeigeEngineMod.environment().weather(level);
        if (weather != Weather.INHERIT) ci.setReturnValue(weather == Weather.CLEAR ? 0f : 1f);
    }

    @Inject(method = "m_46661_", at = @At("HEAD"), cancellable = true, remap = false)
    private void neigeengine$thunder(float partial, @NotNull CallbackInfoReturnable<Float> ci) {
        if ((Object) this instanceof ClientLevel level && NeigeEngineMod.environment().weather(level) != Weather.INHERIT) {
            ci.setReturnValue(0f);
        }
    }
}
