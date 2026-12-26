package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ChatComponent;
import pers.neige.engine.client.gui.ChatSurface;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin implements ChatSurface.InputOwner {
    @Shadow protected EditBox input;
    @Shadow private ChatComponent.DisplayMode displayMode;
    @Override
    public boolean neigeengine$ownsChatInput(EditBox widget) {
        return input == widget && displayMode != null && !displayMode.showRestrictedPrompt;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void neigeengine$prepare(GuiGraphicsExtractor graphics, int x, int y, float dt, CallbackInfo ci) {
        if (displayMode == null || displayMode.showRestrictedPrompt || input == null) return;
        var surface = ChatSurface.current();
        if (surface != null) surface.prepare((ChatScreen)(Object)this, input);
    }
    // Keep vanilla history, command suggestions and the real input widget.
    @Redirect(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void neigeengine$chatBar(@NonNull GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color) {
        ChatScreen screen = (ChatScreen)(Object)this;
        var surface = ChatSurface.current();
        if (displayMode != null && !displayMode.showRestrictedPrompt && surface != null && surface.replacesInput(screen)) return;
        if (!NeigeEngineMod.replacesChat(screen)) graphics.fill(x, y, right, bottom, color);
    }
}
