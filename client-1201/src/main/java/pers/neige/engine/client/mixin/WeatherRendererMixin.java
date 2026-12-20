package pers.neige.engine.client.mixin;

import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import pers.neige.engine.client.NeigeEngineMod;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.common.network.EnvironmentPreset.Weather;

@Mixin(LevelRenderer.class)
abstract class WeatherRendererMixin {
    @Inject(method = "m_253054_", at = @At("HEAD"), cancellable = true, remap = false)
    private void neigeengine$clouds(@NotNull CallbackInfo ci) {
        if (!NeigeEngineMod.environment().renderClouds()) ci.cancel();
    }

    @Redirect(method = "m_109703_", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/biome/Biome;m_264473_()Z"), remap = false)
    private boolean neigeengine$hasWeather(@NotNull Biome biome) {
        var weather = NeigeEngineMod.environment().currentWeather();
        return weather == Weather.INHERIT ? biome.hasPrecipitation() : weather != Weather.CLEAR;
    }

    @Redirect(method = "m_109703_", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/biome/Biome;m_264600_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"), remap = false)
    private Biome.@NotNull Precipitation neigeengine$column(@NotNull Biome biome, @NotNull BlockPos pos) {
        return NeigeEngineMod.environment().column(biome.getPrecipitationAt(pos));
    }
}
