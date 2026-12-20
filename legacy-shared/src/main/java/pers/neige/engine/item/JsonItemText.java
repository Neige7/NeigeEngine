package pers.neige.engine.item;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.item.LegacyText;

/** Reads 1.20.1 display JSON directly. Never decode a Minecraft component or visit hover/click data. */
public final class JsonItemText {
    private final @NonNull LegacyText out = new LegacyText();
    private final boolean plain;
    // A translation can reference the same argument many times, including another translation.
    private int remaining = 1 << 18;

    private JsonItemText(boolean plain) { this.plain = plain; }

    public static @Nullable String render(@NonNull String json, boolean ignoreColor) {
        if (json.isEmpty() || json.length() > 65535) return null;
        // Most unstyled lore is a quoted string or exactly one text field. Avoid a reader and tree in that case.
        if (json.charAt(0) == '"' || json.startsWith("{\"text\":\"")) {
            int start = json.charAt(0) == '"' ? 1 : 9;
            int end = json.length() - (start == 1 ? 1 : 2);
            if (end >= start && json.charAt(end) == '"' && (start == 1 || json.endsWith("}"))) {
                int i = start;
                for (; i < end; i++) {
                    char c = json.charAt(i);
                    if (c < 32 || c == '"' || c == '\\') break;
                }
                if (i == end) return json.substring(start, end);
            }
        }
        try (val reader = new JsonReader(new StringReader(json))) {
            val parser = new JsonItemText(ignoreColor);
            val node = parser.read(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT) return null;
            parser.visit(node, LegacyText.DEFAULT);
            return parser.out.toString();
        } catch (IOException | IllegalStateException | IllegalArgumentException malformed) {
            return null;
        }
    }

    // Field order is arbitrary. Hold only visible text, optional arguments and style overrides.
    private static final class Part {
        private @Nullable String text, key, fallback;
        private int mask, flags;
        private @NonNull List<Part> args = List.of();
        private @NonNull List<Part> children = List.of();
    }

    private @NonNull Part read(@NonNull JsonReader in, int depth) throws IOException {
        if (depth >= 64) throw new IOException("Nested item text");
        if (in.peek() == JsonToken.BEGIN_ARRAY) {
            // Vanilla attaches every subsequent element to the first component.
            in.beginArray();
            if (!in.hasNext()) throw new IOException("Empty component");
            val parent = read(in, depth + 1);
            val children = new ArrayList<>(parent.children);
            while (in.hasNext()) children.add(read(in, depth + 1));
            in.endArray();
            parent.children = children;
            return parent;
        }
        val part = new Part();
        if (in.peek() != JsonToken.BEGIN_OBJECT) {
            part.text = scalar(in);
            return part;
        }
        in.beginObject();
        while (in.hasNext()) {
            val field = in.nextName();
            switch (field) {
                case "text" -> part.text = scalar(in);
                case "translate" -> part.key = in.nextString();
                case "fallback" -> part.fallback = in.nextString();
                case "with", "extra" -> {
                    val values = new ArrayList<Part>();
                    in.beginArray();
                    while (in.hasNext()) values.add(read(in, depth + 1));
                    in.endArray();
                    if ("extra".equals(field)) part.children = values;
                    else part.args = values;
                }
                default -> {
                    if (plain) in.skipValue();
                    else style(in, field, part);
                }
            }
        }
        in.endObject();
        return part;
    }

    private static @NonNull String scalar(@NonNull JsonReader in) throws IOException {
        return in.peek() == JsonToken.BOOLEAN ? Boolean.toString(in.nextBoolean()) : in.nextString();
    }

    private static void style(@NonNull JsonReader in, @NonNull String field, @NonNull Part part) throws IOException {
        int flag = switch (field) {
            case "color" -> LegacyText.COLOR;
            case "bold" -> LegacyText.BOLD;
            case "italic" -> LegacyText.ITALIC;
            case "underlined" -> LegacyText.UNDERLINED;
            case "strikethrough" -> LegacyText.STRIKETHROUGH;
            case "obfuscated" -> LegacyText.OBFUSCATED;
            default -> 0;
        };
        if (flag == 0) {
            in.skipValue();
            return;
        }
        int value;
        if (flag == LegacyText.COLOR) {
            value = LegacyText.namedColor(in.nextString(), -1);
            if (value < 0) return;
        } else {
            value = (in.peek() == JsonToken.BOOLEAN ? in.nextBoolean() : Boolean.parseBoolean(in.nextString())) ? flag : 0;
        }
        part.mask |= flag;
        part.flags = part.flags & ~flag | value;
    }

    private void visit(@NonNull Part part, int parent) {
        int style = (parent & ~part.mask) | part.flags;
        if (--remaining < 0) throw new IllegalArgumentException("Item text too large");
        if (part.text != null) {
            consume(part.text.length());
            out.append(part.text, style);
        } else if (part.key != null) {
            val pattern = English.VALUES.getOrDefault(part.key, part.fallback == null ? part.key : part.fallback);
            consume(pattern.length());
            out.translate(pattern, style, part.args.size(), i -> visit(part.args.get(i), style));
        }
        for (val child : part.children) visit(child, style);
    }

    private void consume(int size) {
        if ((remaining -= size) < 0) throw new IllegalArgumentException("Item text too large");
    }

    private static final class English {
        private static final @NonNull Map<String, String> VALUES = load();

        private static @NonNull Map<String, String> load() {
            try (val stream = JsonItemText.class.getResourceAsStream("/assets/minecraft/lang/en_us.json")) {
                if (stream == null) return Map.of();
                val values = new HashMap<String, String>();
                val reader = new JsonReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                reader.beginObject();
                while (reader.hasNext()) values.put(reader.nextName(), reader.nextString());
                reader.endObject();
                return values;
            } catch (IOException invalid) {
                return Map.of();
            }
        }
    }
}
