package pers.neige.engine.client.text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/**
 * Lightweight client copy of NeigeItems' multiple-string-searcher usage.
 * Matching is non-overlapping and prefers the longest search string at a position.
 */
@Getter
public final class StringSearcher {
    public record Token(@NonNull String fragment, boolean match) {
    }

    private final @NonNull Node root;
    private final boolean ignoreOverlaps;

    private StringSearcher(Node root, boolean ignoreOverlaps) {
        this.root = root;
        this.ignoreOverlaps = ignoreOverlaps;
    }

    public @NonNull List<Token> tokenize(@Nullable String input) {
        if (input == null || input.isEmpty()) return List.of();
        val result = new ArrayList<Token>();
        val plain = new StringBuilder();
        int index = 0;
        while (index < input.length()) {
            val match = matchAt(input, index);
            if (match == null) {
                plain.append(input.charAt(index++));
                continue;
            }
            if (!plain.isEmpty()) {
                result.add(new Token(plain.toString(), false));
                plain.setLength(0);
            }
            result.add(new Token(input.substring(index, match.end), true));
            index = ignoreOverlaps ? match.end : index + 1;
        }
        if (!plain.isEmpty()) result.add(new Token(plain.toString(), false));
        return result;
    }

    private @Nullable Match matchAt(@NonNull String input, int start) {
        Node node = root;
        int index = start;
        int longest = -1;
        while (index < input.length()) {
            node = node.children.get(input.charAt(index));
            if (node == null) break;
            index++;
            if (node.terminal) longest = index;
        }
        return longest < 0 ? null : new Match(longest);
    }

    public static @NonNull Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final @NonNull Set<String> values = new LinkedHashSet<>();
        private boolean ignoreOverlaps;

        public Builder ignoreOverlaps() {
            ignoreOverlaps = true;
            return this;
        }

        public @NonNull Builder addSearchString(@Nullable String value) {
            if (value != null && !value.isEmpty()) values.add(value);
            return this;
        }

        public @NonNull StringSearcher build() {
            val root = new Node();
            for (val value : values) {
                var node = root;
                for (char current : value.toCharArray()) {
                    node = node.children.computeIfAbsent(current, ignored -> new Node());
                }
                node.terminal = true;
            }
            return new StringSearcher(root, ignoreOverlaps);
        }
    }

    private static final class Node {
        private final @NonNull java.util.Map<Character, Node> children = new java.util.HashMap<>();
        private boolean terminal;
    }

    private record Match(int end) {
    }
}
