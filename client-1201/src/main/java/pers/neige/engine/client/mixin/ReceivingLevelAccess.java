package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Multiplayer 1.20.1 exposes a ready bit, unlike the integrated server's chunk counter. */
@Mixin(ReceivingLevelScreen.class)
public interface ReceivingLevelAccess {
    @Accessor(value = "f_202371_", remap = false)
    boolean neigeengine$received();
}
