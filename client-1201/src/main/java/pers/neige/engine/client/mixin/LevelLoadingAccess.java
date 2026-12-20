package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelLoadingScreen.class)
public interface LevelLoadingAccess {
    @Accessor(value = "f_96138_", remap = false)
    net.minecraft.server.level.progress.StoringChunkProgressListener neigeengine$listener();

}
