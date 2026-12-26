package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.gui.ChatSurface;
import org.spongepowered.asm.mixin.injection.Redirect;
import pers.neige.engine.client.NeigeEngineMod;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin implements ChatSurface.InputOwner {
    @Shadow(remap = false) protected EditBox f_95573_;

    @Override public boolean neigeengine$ownsChatInput(EditBox widget) {
        var mc = Minecraft.getInstance();
        return widget != null && widget == f_95573_ && mc.getChatStatus().isChatAllowed(mc.isLocalServer());
    }

    @Inject(method = "m_88315_", at = @At("HEAD"), remap = false)
    private void neigeengine$prepare(GuiGraphics graphics, int x, int y, float dt, CallbackInfo ci) {
        var surface = ChatSurface.current();
        if (surface != null && neigeengine$ownsChatInput(f_95573_)) surface.prepare((ChatScreen)(Object)this, f_95573_);
    }

    // Keep vanilla history, command suggestions and the real input widget. Replace only its background.
    @Redirect(method = "m_88315_", remap = false, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;m_280509_(IIIII)V"))
    private void neigeengine$chatBar(@NonNull GuiGraphics graphics, int x, int y, int right, int bottom, int color) {
        var screen = (ChatScreen)(Object)this;
        var surface = ChatSurface.current();
        if (surface != null && neigeengine$ownsChatInput(f_95573_) && surface.replacesInput(screen)) return;
        if (!NeigeEngineMod.replacesChat(screen)) graphics.fill(x, y, right, bottom, color);
    }
}
