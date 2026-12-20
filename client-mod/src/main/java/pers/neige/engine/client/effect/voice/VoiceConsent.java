package pers.neige.engine.client.effect.voice;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMessageBox;
import org.lwjgl.sdl.SDL_MessageBoxButtonData;
import org.lwjgl.sdl.SDL_MessageBoxData;
import org.lwjgl.system.MemoryStack;

final class VoiceConsent {
    private VoiceConsent() {}

    static boolean confirm(@NonNull String text) {
        try (val stack = MemoryStack.stackPush()) {
            val buttons = SDL_MessageBoxButtonData.calloc(2, stack);
            buttons.get(0).buttonID(0).text(stack.UTF8("拒绝")).flags(
                SDLMessageBox.SDL_MESSAGEBOX_BUTTON_RETURNKEY_DEFAULT | SDLMessageBox.SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT);
            buttons.get(1).buttonID(1).text(stack.UTF8("允许"));
            val dialog = SDL_MessageBoxData.calloc(stack).window(Minecraft.getInstance().getWindow().handle())
                .title(stack.UTF8("NeigeEngine 本地语音授权")).message(stack.UTF8(text)).buttons(buttons);
            val selected = stack.ints(-1);
            return SDLMessageBox.SDL_ShowMessageBox(dialog, selected) && selected.get(0) == 1;
        }
    }
}
