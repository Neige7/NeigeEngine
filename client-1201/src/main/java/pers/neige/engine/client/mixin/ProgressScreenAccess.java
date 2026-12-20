package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.screens.ProgressScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ProgressScreen.class)
public interface ProgressScreenAccess {
    @Accessor(value = "f_96509_", remap = false)
    boolean neigeengine$stopped();

    @Accessor(value = "f_96508_", remap = false)
    int neigeengine$progress();
}
