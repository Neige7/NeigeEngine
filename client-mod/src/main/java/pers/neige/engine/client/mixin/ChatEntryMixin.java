package pers.neige.engine.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.client.gui.ChatSurface;

/** Delegate only when the registered client owns this chat widget. */
@Mixin(EditBox.class)
abstract class ChatEntryMixin {
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void neigeengine$entry(GuiGraphicsExtractor graphics, int x, int y, float dt, CallbackInfo ci) {
        var surface = ChatSurface.forInput((EditBox)(Object)this);
        if (surface != null && surface.input((EditBox)(Object)this, graphics, cursorPos, highlightPos)) ci.cancel();
    }
    @Inject(method = "findClickedPositionInText", at = @At("HEAD"), cancellable = true)
    private void neigeengine$caret(MouseButtonEvent event, CallbackInfoReturnable<Integer> ci) {
        var surface = ChatSurface.forInput((EditBox)(Object)this);
        if (surface == null) return;
        int i = surface.index((EditBox)(Object)this, event.x());
        if (i >= 0 && i <= ((EditBox)(Object)this).getValue().length()) ci.setReturnValue(i);
    }
}
