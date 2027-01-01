package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.components.MultiLineEditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import pers.neige.engine.client.platform.Multiline;

/** 1.20.1 inlines both colors in renderContents. Preserve vanilla selection and scrolling. */
@Mixin(MultiLineEditBox.class)
public abstract class MultilineColorMixin {
    @ModifyConstant(method = "m_239197_", remap = false, constant = {
        @Constant(intValue = 0xFFE0E0E0), @Constant(intValue = 0xFFD0D0D0)
    })
    private int neigeengine$editorColor(int original) {
        return (Object) this instanceof Multiline box ? box.colorOr(original) : original;
    }
}
