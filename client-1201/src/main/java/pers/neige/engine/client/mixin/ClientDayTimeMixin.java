package pers.neige.engine.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.client.NeigeEngineMod;

/** LevelTimeAccess.dayTime reads the level data directly when evaluating sun and moon angles. */
@Mixin(ClientLevel.ClientLevelData.class)
abstract class ClientDayTimeMixin {
    @Inject(method = "m_6792_", at = @At("HEAD"), cancellable = true, remap = false)
    private void neigeengine$day(@NotNull CallbackInfoReturnable<Long> ci) {
        var level = Minecraft.getInstance().level;
        if (level == null || level.getLevelData() != (Object) this) return;
        int time = NeigeEngineMod.environment().time(level);
        if (time >= 0) ci.setReturnValue((long) time);
    }
}
