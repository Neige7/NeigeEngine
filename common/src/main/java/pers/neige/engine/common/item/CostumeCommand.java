package pers.neige.engine.common.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/** Shared wire grammar. A named slot selects an existing equipment view without masking armor. */
public record CostumeCommand(String anchor, String slot, int layer, String model, Map<String, Integer> dyes) {
    private static final Set<String> ANCHORS = Set.of("head", "chest", "legs", "feet");
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_.-]{1,48}");
    private static final Pattern COLOR = Pattern.compile("[a-fA-F0-9]{6}");

    public CostumeCommand {
        dyes = Map.copyOf(dyes);
    }

    public boolean custom() { return !anchor.equals(slot); }
    public boolean extended() { return custom() || !dyes.isEmpty(); }
    public String view() { return model + "/" + anchor; }

    /** Syntax: head[:name[@1..255]] model [bone=RRGGBB ...]. */
    public static @Nullable CostumeCommand parse(String input) {
        if (input == null || input.length() > 2048) return null;
        var args = input.trim().split("\\s+");
        if (args.length < 2 || args.length > 21 || args[1].contains("/")) return null;
        var parts = args[0].split(":", -1);
        if (parts.length > 2 || !ANCHORS.contains(parts[0])) return null;
        int layer = 0;
        if (parts.length == 2) {
            var key = parts[1].split("@", -1);
            if (key.length > 2 || !NAME.matcher(key[0]).matches()) return null;
            if (key.length == 2) {
                if (!key[1].matches("[1-9][0-9]{0,2}")) return null;
                layer = Integer.parseInt(key[1]);
                if (layer > 255) return null;
            }
        }
        if ("restore".equals(args[1]) && args.length != 2) return null;
        var colors = new HashMap<String, Integer>();
        int bones = 0;
        for (int i = 2; i < args.length; i++) {
            var pair = args[i].split("=", -1);
            if (pair.length != 2 || !COLOR.matcher(pair[1]).matches()) return null;
            if (!pair[0].equals("@r") && !pair[0].equals("@g") && !pair[0].equals("@b")
                && (++bones > 16 || !NAME.matcher(pair[0]).matches())) return null;
            if (colors.put(pair[0], 0xff000000 | Integer.parseInt(pair[1], 16)) != null) return null;
        }
        return new CostumeCommand(parts[0], args[0], layer, args[1], colors);
    }
}
