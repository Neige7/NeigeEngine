package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.screens.ProgressScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ProgressScreen.class)
public interface ProgressScreenAccess {
    @Accessor("stop")
    boolean neigeengine$stopped();

    @Accessor("progress")
    int neigeengine$progress();
}
