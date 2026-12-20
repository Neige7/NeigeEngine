package pers.neige.engine.client.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pers.neige.engine.client.effect.camera.CameraHooks;

@Mixin(Camera.class)
abstract class CameraMixin {
    @ModifyArg(method = "m_90575_", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Camera;m_90566_(D)D"), index = 0, remap = false)
    private double neigeengine$zoom(double distance) { return CameraHooks.distance(distance); }
}
