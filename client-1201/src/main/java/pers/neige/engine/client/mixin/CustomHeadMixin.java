package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import pers.neige.engine.client.effect.world.EquipmentFrame;

@Mixin(CustomHeadLayer.class)
abstract class CustomHeadMixin {
    @Inject(method = "m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
        at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$hide(@NotNull PoseStack stack, @NotNull MultiBufferSource buffers, int light,
                                  @NotNull LivingEntity entity, float limb, float speed, float partial,
                                  float age, float yaw, float pitch,
                                  @NotNull CallbackInfo ci) {
        if (EquipmentFrame.masked(entity, EquipmentSlot.HEAD)) ci.cancel();
    }
}
