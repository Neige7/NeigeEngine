package pers.neige.engine.client.effect.voice;

import lombok.NonNull;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

final class VoiceConsent {
    private VoiceConsent() {}

    static boolean confirm(@NonNull String text) {
        // The native dialog is local to the player. Closing it or accepting the default denies access.
        return TinyFileDialogs.tinyfd_messageBox("NeigeEngine 本地语音授权", text, "yesno", "question", false);
    }
}
