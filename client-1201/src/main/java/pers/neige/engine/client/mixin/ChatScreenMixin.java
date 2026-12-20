package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    // Keep vanilla history, command suggestions and the real input widget. Replace only its background.
    @Redirect(method = "m_88315_", remap = false, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;m_280509_(IIIII)V"))
    private void neigeengine$chatBar(@NonNull GuiGraphics graphics, int x, int y, int right, int bottom, int color) {
        if (!NeigeEngineMod.replacesChat((ChatScreen) (Object) this)) graphics.fill(x, y, right, bottom, color);
    }
}
