package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
    @Inject(method = "appendItemLayers", at = @At("HEAD"), cancellable = true)
    private void neigeengine$item(@NonNull ItemStackRenderState state, @NonNull ItemStack stack,
                                  @NonNull ItemDisplayContext display, @Nullable Level level,
                                  @Nullable ItemOwner owner, int seed, @NonNull CallbackInfo callback) {
        if (NeigeEngineMod.itemModel(state, stack, display)) callback.cancel();
    }
}
