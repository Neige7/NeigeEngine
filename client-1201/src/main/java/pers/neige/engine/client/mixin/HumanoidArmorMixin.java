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
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import pers.neige.engine.client.effect.world.EquipmentFrame;

@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorMixin {
    @Inject(method = "m_117118_",
        at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$hide(@NotNull PoseStack stack, @NotNull MultiBufferSource buffers, @NotNull LivingEntity entity,
                                  @NotNull EquipmentSlot slot, int light, net.minecraft.client.model.@NotNull HumanoidModel<?> model,
                                  @NotNull CallbackInfo ci) {
        if (EquipmentFrame.masked(entity, slot)) ci.cancel();
    }
}
