package pers.neige.engine.client.mixin;

import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.client.gui.ChatSurface;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;

@Mixin(ChatComponent.class)
abstract class ChatContentMixin {
    @Shadow(remap = false) @Final private List<GuiMessage> f_93760_; // allMessages
    @Unique private boolean neigeengine$custom;

    @Inject(method = "m_280165_", at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$draw(GuiGraphics graphics, int tick, int x, int y, CallbackInfo ci) {
        neigeengine$custom = false;
        var surface = ChatSurface.current();
        if (surface == null) return;
        var mc = Minecraft.getInstance();
        if (mc.options.chatVisibility().get() == net.minecraft.world.entity.player.ChatVisiblity.HIDDEN
                || !mc.getChatStatus().isChatAllowed(mc.isLocalServer())) return;
        // The Forge transcript already contains only accepted messages, newest first.
        var lines = List.copyOf(f_93760_.subList(0, Math.min(100, f_93760_.size())));
        if (surface.draw(new GuiGraphicsExtractor(graphics), lines, tick, mc.screen instanceof ChatScreen)) {
            neigeengine$custom = true;
            ci.cancel();
        }
    }

    @Inject(method = {"m_93800_", "m_240463_"}, at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$noHiddenLinks(CallbackInfoReturnable<Object> ci) {
        if (neigeengine$custom && ChatSurface.current() != null) ci.setReturnValue(null);
    }

    @Inject(method = "m_93772_", at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$noHiddenQueue(CallbackInfoReturnable<Boolean> ci) {
        if (neigeengine$custom && ChatSurface.current() != null) ci.setReturnValue(false);
    }
}
