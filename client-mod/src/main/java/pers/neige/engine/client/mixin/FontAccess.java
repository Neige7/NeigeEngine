package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Font.class)
public interface FontAccess {
    @Accessor("provider")
    @NonNull Font.Provider neigeengine$provider();

    @Invoker("getGlyphSource")
    @NonNull GlyphSource neigeengine$source(@NonNull FontDescription description);
}
