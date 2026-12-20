package pers.neige.engine.client.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Camera.class)
public interface CameraAccess {
    @Invoker(value = "m_90584_", remap = false)
    void neigeengine$position(double x, double y, double z);
}
