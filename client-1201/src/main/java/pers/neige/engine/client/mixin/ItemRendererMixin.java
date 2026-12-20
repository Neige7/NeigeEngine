package pers.neige.engine.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.platform.ItemRenderContext;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @Inject(method = "m_115143_", at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$item(@NotNull ItemStack item, @NotNull ItemDisplayContext display, boolean left,
                                  @NotNull PoseStack stack, @NotNull MultiBufferSource buffers,
                                  int light, int overlay, @NotNull BakedModel original, @NotNull CallbackInfo ci) {
        if (!item.isEmpty() && NeigeEngineMod.itemModel(new ItemRenderContext(stack, buffers, light, overlay), item, display)) {
            ci.cancel();
        }
    }
}
