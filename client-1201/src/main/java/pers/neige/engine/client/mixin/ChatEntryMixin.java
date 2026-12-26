package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.neige.engine.client.gui.ChatSurface;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;

@Mixin(EditBox.class)
abstract class ChatEntryMixin {
    @Shadow(remap = false) private int f_94102_; // highlightPos

    @Inject(method = "m_87963_", at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$input(GuiGraphics graphics, int x, int y, float dt, CallbackInfo ci) {
        var widget = (EditBox)(Object)this;
        var surface = ChatSurface.forInput(widget);
        if (surface != null && surface.input(widget, new GuiGraphicsExtractor(graphics), widget.getCursorPosition(), f_94102_))
            ci.cancel();
    }

    @Inject(method = "m_5716_", at = @At("HEAD"), remap = false, cancellable = true)
    private void neigeengine$caret(double x, double y, CallbackInfo ci) {
        var widget = (EditBox)(Object)this;
        var surface = ChatSurface.forInput(widget);
        if (surface == null) return;
        int index = surface.index(widget, x);
        if (index >= 0 && index <= widget.getValue().length()) {
            widget.moveCursorTo(index);
            ci.cancel();
        }
    }
}
