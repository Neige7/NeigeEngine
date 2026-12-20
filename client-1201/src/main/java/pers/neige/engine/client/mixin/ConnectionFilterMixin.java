package pers.neige.engine.client.mixin;

import lombok.val;
import net.minecraft.network.Connection;
import net.minecraftforge.network.filters.VanillaConnectionNetworkFilter;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A proxy backend switch sends another login packet on the same channel.
 * Forge 47 would insert its existing filter twice and abort the registry packet.
 */
@Mixin(value = VanillaConnectionNetworkFilter.class, remap = false)
abstract class ConnectionFilterMixin {
    @Inject(method = "isNecessary", at = @At("RETURN"), cancellable = true)
    private void neigeengine$reuseFilter(@NotNull Connection connection, @NotNull CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) return;
        val existing = connection.channel().pipeline().get("forge:vanilla_filter");
        if (existing != null && existing.getClass().equals(getClass())) result.setReturnValue(false);
    }
}
