package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(WeatherEffectRenderer.class)
abstract class WeatherRendererMixin {
    @Redirect(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float neigeengine$intensity(@NonNull ClientLevel level, float partial) {
        return switch (NeigeEngineMod.environment().weather(level)) {
            case CLEAR -> 0;
            case RAIN, SNOW -> 1;
            case INHERIT -> level.getRainLevel(partial);
        };
    }

    @Redirect(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private @NonNull Precipitation neigeengine$precipitation(@NonNull ClientLevel level, @NonNull BlockPos pos) {
        return switch (NeigeEngineMod.environment().weather(level)) {
            case RAIN -> Precipitation.RAIN;
            case SNOW -> Precipitation.SNOW;
            case CLEAR -> Precipitation.NONE;
            case INHERIT -> level.getPrecipitationAt(pos);
        };
    }
}
