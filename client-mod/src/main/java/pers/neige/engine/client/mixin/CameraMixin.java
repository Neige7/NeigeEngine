package pers.neige.engine.client.mixin;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow protected abstract void setPosition(@NonNull Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    // The vanilla alignment overwrites the position after ComputeCameraAngles.
    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void neigeengine$path(float partialTick, @NonNull CallbackInfo callback) {
        val pose = NeigeEngineMod.cameraPose((Camera) (Object) this, partialTick);
        if (pose == null) return;
        setPosition(new Vec3(pose.x(), pose.y(), pose.z()));
        setRotation(pose.yaw(), pose.pitch(), pose.roll());
    }
}
