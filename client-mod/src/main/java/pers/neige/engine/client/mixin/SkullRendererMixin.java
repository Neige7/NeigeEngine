package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.block.SkullModels;

@Mixin(SkullBlockRenderer.class)
abstract class SkullRendererMixin implements BlockEntityRenderer<SkullBlockEntity, SkullBlockRenderState> {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/level/block/entity/SkullBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/SkullBlockRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At("HEAD"), cancellable = true)
    private void neigeengine$extract(SkullBlockEntity skull, SkullBlockRenderState state, float partial,
                                     Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crack, CallbackInfo ci) {
        var holder = (SkullModels.Holder)state;
        holder.neigeengine$frame(null);
        if (SkullModels.lookup(skull) == null) return;
        BlockEntityRenderState.extractBase(skull, state, crack);
        var frame = SkullModels.extract(skull, camera, partial, state.lightCoords);
        if (frame != null) {
            holder.neigeengine$frame(frame);
            ci.cancel();
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/SkullBlockRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void neigeengine$submit(SkullBlockRenderState state, PoseStack stack, SubmitNodeCollector collector,
                                    CameraRenderState camera, CallbackInfo ci) {
        var frame = ((SkullModels.Holder)state).neigeengine$frame();
        if (frame == null) return;
        ci.cancel();
        frame.submit(stack, collector);
    }

    @Override public AABB getRenderBoundingBox(SkullBlockEntity skull) {
        var def = SkullModels.lookup(skull);
        if (def == null) return BlockEntityRenderer.super.getRenderBoundingBox(skull);
        return new AABB(skull.getBlockPos()).inflate(def.forceRender() ? def.range() : 8);
    }

    @Override public boolean shouldRender(SkullBlockEntity skull, Vec3 camera) {
        var def = SkullModels.lookup(skull);
        return def == null ? BlockEntityRenderer.super.shouldRender(skull, camera)
                : skull.getBlockPos().distToCenterSqr(camera) <= def.range() * def.range();
    }
}
