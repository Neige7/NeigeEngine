package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    // Keep vanilla history, command suggestions and the real input widget. Replace only its background.
    @Redirect(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void neigeengine$chatBar(@NonNull GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color) {
        if (!NeigeEngineMod.replacesChat((ChatScreen) (Object) this)) graphics.fill(x, y, right, bottom, color);
    }
}
