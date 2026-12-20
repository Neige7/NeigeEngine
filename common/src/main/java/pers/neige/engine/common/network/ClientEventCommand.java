package pers.neige.engine.common.network;

import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Control only. Scripts are part of the server's public event catalog, never the signal payload. */
public record ClientEventCommand(@NonNull String operation, @NonNull String name, @NonNull String value) {
    public static boolean validName(@NonNull String name) {
        return !name.isBlank() && name.length() <= 64 && name.chars().noneMatch(Character::isWhitespace);
    }

    public static @Nullable ClientEventCommand parse(@NonNull String input) {
        if (input.length() > 512) return null;
        val words = input.trim().split("\\s+", 3);
        if (words.length < 2 || !validName(words[1])) return null;
        return switch (words[0]) {
            case "subscribe", "unsubscribe", "cancel" ->
                words.length == 2 ? new ClientEventCommand(words[0], words[1], "") : null;
            case "emit" -> new ClientEventCommand("emit", words[1], words.length == 3 ? words[2] : "");
            default -> null;
        };
    }
}
