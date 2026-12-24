package pers.neige.engine.client.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.gui.ChatSurface;

@Mixin(ChatComponent.class)
abstract class ChatContentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow private Predicate<GuiMessage> visibleMessageFilter;

    private boolean neigeengine$customTranscript;

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void neigeengine$transcript(GuiGraphicsExtractor graphics, Font font, int tick, int mouseX, int mouseY,
                                        ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
        neigeengine$customTranscript = false;
        if (mode.showRestrictedPrompt) return;
        var surface = ChatSurface.current();
        if (surface == null) return;
        var messages = new ArrayList<GuiMessage>(Math.min(100, allMessages.size()));
        for (var line : allMessages) {
            if (visibleMessageFilter.test(line)) messages.add(line);
            if (messages.size() >= 100) break;
        }
        if (surface.draw(graphics, List.copyOf(messages), tick, mode.foreground)) {
            neigeengine$customTranscript = true;
            ci.cancel();
        }
    }

    // Suppress hit tests on hidden vanilla text. The real edit box and suggestions stay active.
    @Inject(method = "captureClickableText", at = @At("HEAD"), cancellable = true)
    private void neigeengine$noHiddenLinks(CallbackInfo ci) {
        if (neigeengine$customTranscript && ChatSurface.current() != null) ci.cancel();
    }
}
