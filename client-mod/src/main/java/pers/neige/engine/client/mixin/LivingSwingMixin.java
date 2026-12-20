package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.client.effect.world.SwingTracker;

@Mixin(LivingEntity.class)
abstract class LivingSwingMixin implements SwingTracker {
    @Unique private int neigeengine$lastSwing = -1;

    @Inject(method = "swing", at = @At("RETURN"))
    private void neigeengine$trackSwing(@NonNull CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) neigeengine$lastSwing = ((LivingEntity) (Object) this).tickCount;
    }

    @Override
    public int neigeengine$swingTick() {
        return neigeengine$lastSwing;
    }
}
