package pers.neige.engine.client.effect.input;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.resource.ResourceHash;

/** A server may name a profile, but never supplies a path or sees the player's choices. */
public final class KeyProfile {
    public record Entry(@NonNull String key, int mods, boolean editable, @NonNull String name, @NonNull String category,
                 @NonNull List<String> chord, int window) {
        Entry(@NonNull String key, int mods, boolean editable, @NonNull String name, @NonNull String category) {
            this(key, mods, editable, name, category, List.of(), 0);
        }

        public int length() { return key.split(" ").length; }
    }

    final @NonNull Map<String, Entry> entries = new LinkedHashMap<>();
    private final @NonNull Map<String, Entry> bindings = java.util.Collections.unmodifiableMap(entries);

    public void define(@NonNull String id, @NonNull Entry entry) { entries.put(id, entry); }

    public @NonNull Map<String, Entry> bindings() { return bindings; }
    private final @NonNull Map<String, String> selected = new LinkedHashMap<>();
    private final @NonNull Properties stored = new Properties();
    private final @NonNull Path file;
    private final @NonNull Predicate<String> valid;
    private boolean readFailed;

    public KeyProfile(@NonNull Path directory, @NonNull String server, @NonNull String profile, @NonNull Predicate<String> valid) {
        val scope = server.trim().toLowerCase(Locale.ROOT) + "\n" + profile;
        file = directory.resolve(ResourceHash.sha256(scope.getBytes(StandardCharsets.UTF_8)) + ".properties");
        this.valid = valid;
    }

    public @NonNull String load() {
        if (!Files.exists(file)) return "default";
        try (val input = Files.newInputStream(file)) {
            stored.load(input);
        } catch (IOException | IllegalArgumentException failure) {
            readFailed = true;
            return "read-error";
        }
        boolean conflict = false;
        for (val id : entries.keySet()) {
            val key = stored.getProperty(id);
            if (key == null || !entries.get(id).editable) continue;
            if (valid(entries.get(id), key) && !conflicts(id, key)) selected.put(id, key);
            else conflict = true;
        }
        return conflict ? "fallback" : "loaded";
    }

    public @NonNull String current(@NonNull String id) {
        return selected.getOrDefault(id, entries.get(id).key);
    }

    public boolean valid(@NonNull Entry entry, @NonNull String key) {
        val steps = key.split(" ", -1);
        if (steps.length != entry.length() || entry.chord.contains(key)) return false;
        for (val step : steps) if (!valid.test(step)) return false;
        return true;
    }

    public @NonNull String label(@NonNull String id) {
        val entry = entries.get(id);
        int mods = entry.mods;
        val prefix = ((mods & 1) != 0 ? "Shift+" : "") + ((mods & 2) != 0 ? "Ctrl+" : "")
            + ((mods & 4) != 0 ? "Alt+" : "") + ((mods & 8) != 0 ? "Super+" : "");
        val chord = entry.chord.isEmpty() ? "" : String.join("+", entry.chord) + "+";
        return prefix + (chord + current(id)).replace("key.keyboard.", "").replace("key.mouse.", "鼠标.")
            .replace(" ", " → ");
    }

    // Reserve all defaults, including those temporarily remapped, so reset always works.
    private boolean conflicts(@NonNull String id, @NonNull String key) {
        val entry = entries.get(id);
        for (val other : entries.entrySet()) {
            if (other.getKey().equals(id) || other.getValue().mods != entry.mods || !other.getValue().chord.equals(entry.chord)) continue;
            if (key.equals(other.getValue().key) || key.equals(selected.get(other.getKey()))) return true;
        }
        return false;
    }

    public @NonNull String bind(@NonNull String id, @Nullable String key) {
        val entry = entries.get(id);
        if (entry == null) return "unknown";
        if (!entry.editable) return "fixed";
        if (readFailed) return "read-error";
        if (key != null && !valid(entry, key)) return "invalid";
        if (key != null && conflicts(id, key)) return "conflict";
        val next = new Properties();
        next.putAll(stored);
        if (key == null || entry.key.equals(key)) next.remove(id);
        else next.setProperty(id, key);
        try {
            Files.createDirectories(file.getParent());
            val temp = Files.createTempFile(file.getParent(), "bindings-", ".tmp");
            try {
                try (val output = Files.newOutputStream(temp)) {
                    next.store(output, "NeigeEngine");
                }
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException failure) {
            return "write-error";
        }
        stored.clear();
        stored.putAll(next);
        if (next.containsKey(id)) selected.put(id, key);
        else selected.remove(id);
        return "ok";
    }
}
