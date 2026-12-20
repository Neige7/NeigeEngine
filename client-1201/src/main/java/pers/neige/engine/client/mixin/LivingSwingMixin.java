package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.effect.world.SwingTracker;
import pers.neige.engine.client.effect.world.LivingSnapshot;
import org.jetbrains.annotations.Nullable;

@Mixin(LivingEntity.class)
abstract class LivingSwingMixin implements SwingTracker, LivingSnapshot.Holder {
    @Unique private @Nullable LivingSnapshot neigeengine$frame;

    @Override public @Nullable LivingSnapshot neigeengine$frame() { return neigeengine$frame; }
    @Override public void neigeengine$frame(@Nullable LivingSnapshot frame) { neigeengine$frame = frame; }

    @Unique private int neigeengine$lastSwing = -1;

    @Inject(method = "m_21011_", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;f_20911_:Z", opcode = 181), remap = false)
    private void neigeengine$trackSwing(@NonNull CallbackInfo ci) {
        neigeengine$lastSwing = ((LivingEntity) (Object) this).tickCount;
    }

    @org.spongepowered.asm.mixin.gen.Invoker(value = "m_21304_", remap = false)
    public abstract int neigeengine$duration();

    @Override
    public int neigeengine$swingTick() {
        return neigeengine$lastSwing;
    }
}
