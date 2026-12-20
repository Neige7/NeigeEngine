package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Font.class)
public interface FontAccess {
    @Invoker(value = "m_92863_", remap = false)
    @NonNull FontSet neigeengine$source(@NonNull ResourceLocation id);
}
