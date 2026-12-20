package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.world.LivingFrame;
import pers.neige.engine.client.effect.world.EquipmentFrame;

@Mixin(LivingEntityRenderer.class)
abstract class LivingRendererMixin extends EntityRenderer<LivingEntity, LivingEntityRenderState> {
    @Shadow public abstract @NonNull net.minecraft.client.model.EntityModel<?> getModel();
    // Mixin requires a bare superclass constructor call, with no generated null-check bytecode.
    protected LivingRendererMixin(@org.jetbrains.annotations.NotNull EntityRendererProvider.Context context) {
        super(context);
    }

    // Run after the NeoForge pre-event. Keep the parent renderer's leash and name handling.
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0), cancellable = true)
    private void neigeengine$replace(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack,
                                     @NonNull SubmitNodeCollector collector, @NonNull CameraRenderState camera,
                                     @NonNull CallbackInfo ci) {
        if (LivingFrame.replace(state, stack, collector)) {
            super.submit(state, stack, collector, camera);
            ci.cancel();
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void neigeengine$seat(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack,
                                  @NonNull SubmitNodeCollector collector, @NonNull CameraRenderState camera,
                                  @NonNull CallbackInfo ci) {
        LivingFrame.tilt(state, stack);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0))
    private void neigeengine$equipment(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack,
                                       @NonNull SubmitNodeCollector collector, @NonNull CameraRenderState camera,
                                       @NonNull CallbackInfo ci) {
        EquipmentFrame.submit(state, stack, collector, getModel());
    }
}
