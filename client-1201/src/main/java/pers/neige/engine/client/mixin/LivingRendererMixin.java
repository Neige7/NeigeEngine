package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import pers.neige.engine.client.effect.world.EquipmentFrame;
import pers.neige.engine.client.effect.world.LivingFrame;
import pers.neige.engine.client.effect.world.LivingSnapshot;
import pers.neige.engine.client.platform.WorldFrame;

@Mixin(LivingEntityRenderer.class)
abstract class LivingRendererMixin extends EntityRenderer<LivingEntity> {
    protected LivingRendererMixin(EntityRendererProvider.@NotNull Context context) { super(context); }

    @Inject(method = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;m_85836_()V", ordinal = 0),
        remap = false, cancellable = true)
    private void neigeengine$replace(@NotNull LivingEntity entity, float yaw, float partial, @NotNull PoseStack stack,
                                     @NotNull MultiBufferSource buffers, int light, @NotNull CallbackInfo ci) {
        var world = WorldFrame.effects();
        if (world == null || !world.hasLivingModels()) return;
        var renderer = (LivingEntityRenderer<?, ?>) (Object) this;
        var state = new LivingSnapshot(entity, partial, light, renderer.getModel() instanceof HumanoidModel<?>, shouldShowName(entity));
        world.extractLiving(entity, state);
        if (LivingFrame.replace(state, stack, buffers)) {
            if (state.nameTag != null) super.render(entity, yaw, partial, stack, buffers, light);
            ci.cancel();
        } else ((LivingSnapshot.Holder) entity).neigeengine$frame(state);
    }

    @Inject(method = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;m_85836_()V", ordinal = 0, shift = At.Shift.AFTER),
        remap = false)
    private void neigeengine$seat(@NotNull LivingEntity entity, float yaw, float partial, @NotNull PoseStack stack,
                                  @NotNull MultiBufferSource buffers, int light, @NotNull CallbackInfo ci) {
        var state = ((LivingSnapshot.Holder) entity).neigeengine$frame();
        if (state != null) LivingFrame.tilt(state, stack);
    }

    @Inject(method = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;m_85849_()V", ordinal = 0),
        remap = false)
    private void neigeengine$equipment(@NotNull LivingEntity entity, float yaw, float partial, @NotNull PoseStack stack,
                                       @NotNull MultiBufferSource buffers, int light, @NotNull CallbackInfo ci) {
        var holder = (LivingSnapshot.Holder) entity;
        var state = holder.neigeengine$frame();
        if (state == null) return;
        holder.neigeengine$frame(null);
        EquipmentFrame.submit(state, stack, buffers, ((LivingEntityRenderer<?, ?>) (Object) this).getModel());
    }
}
