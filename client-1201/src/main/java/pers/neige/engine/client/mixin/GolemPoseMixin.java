package pers.neige.engine.client.mixin;

import net.minecraft.client.model.IronGolemModel;
import net.minecraft.world.entity.animal.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pers.neige.engine.client.effect.world.LivingSnapshot;

@Mixin(IronGolemModel.class)
abstract class GolemPoseMixin {
    private static final String PREPARE = "m_6839_(Lnet/minecraft/world/entity/animal/IronGolem;FFF)V";

    // Vanilla subtracts partialTick from its integer attack counter. Hold both as one fractional value.
    @ModifyVariable(method = PREPARE, at = @At("STORE"), index = 5, remap = false)
    private int neigeengine$attack(int ticks, IronGolem entity, float walk, float speed, float partial) {
        float live = ticks - partial;
        float shown = LivingSnapshot.present(entity, 6, live);
        return shown == live ? ticks : (int)Math.ceil(shown);
    }

    @ModifyVariable(method = PREPARE, at = @At("LOAD"), index = 4, remap = false)
    private float neigeengine$partial(float partial, IronGolem entity) {
        float live = entity.getAttackAnimationTick() - partial;
        float shown = LivingSnapshot.present(entity, 6, live);
        return shown == live ? partial : (float)Math.ceil(shown) - shown;
    }
}
