package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiLineEditBox.class)
public interface MultilineAccess {
    @Accessor(value = "f_238540_", remap = false)
    @NonNull MultilineTextField neigeengine$field();
}
