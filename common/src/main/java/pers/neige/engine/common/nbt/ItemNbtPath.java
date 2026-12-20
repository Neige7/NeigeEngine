package pers.neige.engine.common.nbt;

import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemNbtPath {
    // NeigeUtils separates keys with a backtick and quotes the next character with a backslash.
    public static @NonNull List<String> keys(@NonNull String path) {
        val keys = new ArrayList<String>();
        val key = new StringBuilder();
        val legacy = path.indexOf('`') < 0;
        for (int i = 0; i < path.length(); i++) {
            val c = path.charAt(i);
            if (c == '\\' && i + 1 < path.length()) {
                key.append(path.charAt(++i));
            } else if (c == '`' || (legacy && (c == '.' || c == '/'))) {
                keys.add(key.toString());
                key.setLength(0);
            } else {
                key.append(c);
            }
        }
        keys.add(key.toString());
        return keys;
    }
}
