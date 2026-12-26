package pers.neige.engine.common.network;

import lombok.NonNull;

/** Bounds shared by the server dispatcher and the client. The empty emote command stops the wheel. */
public final class PlayerControlCommand {
    private PlayerControlCommand() {}

    public static boolean valid(@NonNull String[] parts) {
        if (parts.length == 0) return false;
        return switch (parts[0]) {
            case "flight" -> parts.length == 3 && bit(parts[1]) && bit(parts[2]);
            case "emote" -> parts.length == 1 || parts.length == 2 && !parts[1].isEmpty()
                && parts[1].length() <= 128 && parts[1].codePoints().noneMatch(
                    c -> Character.isWhitespace(c) || Character.isISOControl(c));
            default -> false;
        };
    }

    private static boolean bit(String value) {
        return "0".equals(value) || "1".equals(value);
    }
}
