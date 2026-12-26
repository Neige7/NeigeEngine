package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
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

    private static final String RENDER = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    private static final String BOB = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;m_6930_(Lnet/minecraft/world/entity/LivingEntity;F)F";
    // Fourth model access is immediately before prepareMobModel, after the baby walk multiplier.
    private static final String MODEL = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;f_115290_:Lnet/minecraft/client/model/EntityModel;";

    @ModifyVariable(method = RENDER, index = 8, remap = false,
        at = @At(value = "INVOKE", target = BOB))
    private float neigeengine$bodyYaw(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 0, live);
    }

    @ModifyVariable(method = RENDER, index = 10, remap = false,
        at = @At(value = "FIELD", target = MODEL, ordinal = 3))
    private float neigeengine$headYaw(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 1, live);
    }

    @ModifyVariable(method = RENDER, index = 11, remap = false,
        at = @At(value = "FIELD", target = MODEL, ordinal = 3))
    private float neigeengine$pitch(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 2, live);
    }

    @ModifyVariable(method = RENDER, index = 12, remap = false,
        slice = @Slice(from = @At(value = "INVOKE", target = BOB)), at = @At("STORE"))
    private float neigeengine$age(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 3, live);
    }

    @ModifyVariable(method = RENDER, index = 13, remap = false,
        at = @At(value = "FIELD", target = MODEL, ordinal = 3))
    private float neigeengine$speed(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 4, live);
    }

    @ModifyVariable(method = RENDER, index = 14, remap = false,
        at = @At(value = "FIELD", target = MODEL, ordinal = 3))
    private float neigeengine$walk(float live, LivingEntity entity) {
        return LivingSnapshot.present(entity, 5, live);
    }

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
