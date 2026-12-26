package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.block.SkullModels;

@Mixin(SkullBlockRenderer.class)
abstract class SkullRendererMixin implements BlockEntityRenderer<SkullBlockEntity> {
    @Inject(method = "m_6922_(Lnet/minecraft/world/level/block/entity/SkullBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$replace(SkullBlockEntity skull, float partial, PoseStack stack, MultiBufferSource buffers,
                                     int light, int overlay, CallbackInfo ci) {
        var frame = SkullModels.extract(skull, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), partial, light);
        if (frame == null) return;
        frame.submit(stack, buffers);
        ci.cancel();
    }

    @Override public boolean shouldRender(SkullBlockEntity skull, Vec3 camera) {
        var def = SkullModels.lookup(skull);
        return def == null ? Vec3.atCenterOf(skull.getBlockPos()).closerThan(camera, getViewDistance())
            : skull.getBlockPos().distToCenterSqr(camera) <= def.range() * def.range();
    }
}
