package pers.neige.engine.common.nbt;

import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.StringJoiner;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Tooltip-only syntax. Keep item matching and the underlying key grammar unchanged. */
public record ItemNodeQuery(boolean component, @NonNull String path, boolean size, @Nullable String separator) {
    public static @NonNull String resolve(boolean component, @Nullable String expression,
                                         @NonNull Function<ItemNodeQuery, String> lookup) {
        if (expression == null || expression.isEmpty()) return "";
        int pipe = delimiter(expression, '|');
        val path = pipe < 0 ? expression : expression.substring(0, pipe);
        val option = pipe < 0 ? "" : expression.substring(pipe + 1);
        boolean size = option.equals("size");
        val join = option.startsWith("join=") ? option.substring(5).replace("\\n", "\n") : null;
        val fallback = size || join != null ? "" : option;
        if (path.isBlank()) return fallback;

        // Dots and slashes are legal inside a registry ID. Try the original key before
        // interpreting shorthand (including existing literal keys such as "slot[0]").
        val normalized = normalize(path, component);
        if (normalized == null) return fallback;
        if (!normalized.equals(path)) {
            val raw = lookup.apply(new ItemNodeQuery(component, path, size, join));
            if (raw != null) return raw;
        }
        val result = lookup.apply(new ItemNodeQuery(component, normalized, size, join));
        return result == null ? fallback : result;
    }

    private static int delimiter(String text, char delimiter) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\\') i++;
            else if (text.charAt(i) == delimiter) return i;
        }
        return -1;
    }

    /** Translate only unquoted separators and complete, non-negative bracket indices. */
    private static @Nullable String normalize(String path, boolean component) {
        boolean legacy = path.indexOf('`') < 0;
        if (path.indexOf('[') < 0 && path.indexOf(']') < 0 && (!component || !legacy)) return path;
        val result = new StringBuilder();
        boolean start = true;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '\\' && i + 1 < path.length()) {
                result.append(c).append(path.charAt(++i));
            } else if (c == '`' || legacy && (c == '.' || c == '/')) {
                if (start) return null;
                result.append('`');
                start = true;
                continue;
            } else if (c == '[') {
                int end = path.indexOf(']', i + 1);
                if (start || end <= i + 1) return null;
                for (int j = i + 1; j < end; j++) {
                    if (path.charAt(j) < '0' || path.charAt(j) > '9') return null;
                }
                if (end + 1 < path.length()) {
                    char next = path.charAt(end + 1);
                    if (next != '[' && next != '`' && !(legacy && (next == '.' || next == '/'))) return null;
                }
                result.append('`').append(path, i + 1, end);
                i = end;
            } else if (c == ']') return null;
            else result.append(c);
            start = false;
        }
        return start ? null : result.toString();
    }

    public boolean listOperation() {
        return size || separator != null;
    }

    /** Read the typed list directly. An empty list is distinct from a missing field. */
    public @NonNull String format(int length, @NonNull IntFunction<String> entry) {
        if (size) return Integer.toString(length);
        val result = new StringJoiner(separator);
        for (int i = 0; i < length; i++) result.add(entry.apply(i));
        return result.toString();
    }
}
