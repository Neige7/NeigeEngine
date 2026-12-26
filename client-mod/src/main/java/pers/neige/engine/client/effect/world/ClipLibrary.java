package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;

/** Per-resource-generation clip cache. A referenced clip is a single Bedrock animation object. */
final class ClipLibrary {
    @FunctionalInterface
    interface Reader { JsonObject read(String path) throws IOException; }
    record Playback(String name, float rate) {}
    private final Map<String, AnimationClip> loaded;
    @FunctionalInterface
    interface Parser { AnimationClip parse(String key, JsonObject data); }
    private final Parser parser;
    private final java.util.function.BiConsumer<String, String> invalid;
    private final java.util.Set<String> failures = new java.util.HashSet<>();
    private final Map<String, String> references = new HashMap<>();
    private final Map<String, Float> blends = new HashMap<>();
    private boolean rates;
    private final Reader reader;

    ClipLibrary(Reader reader) {
        this(new HashMap<>(), reader, (key, data) -> AnimationClip.parse(data), (path, key) -> {});
    }

    ClipLibrary(Map<String, AnimationClip> loaded, Reader reader, Parser parser,
                java.util.function.BiConsumer<String, String> invalid) {
        this.invalid = invalid;
        this.loaded = loaded;
        this.reader = reader;
        this.parser = parser;
    }

    void load(JsonObject file) {
        if (file.has("animations")) {
            for (var entry : file.getAsJsonObject("animations").entrySet()) {
                parse(entry.getKey(), entry.getValue().getAsJsonObject());
            }
        }
        index(file);
    }

    // Call after the built-in project and external animation file have been merged.
    // Parse all references first so an invalid entry cannot leave half an index behind.
    void index(JsonObject file) {
        boolean variable = file.has("variable-playback") && file.get("variable-playback").getAsBoolean();
        var checked = new HashMap<String, String>();
        if (!file.has("clip-resources")) {
            rates = variable;
            return;
        }
        var refs = file.getAsJsonObject("clip-resources");
        if (refs.size() > 4096) throw new IllegalArgumentException("Excessive animation index");
        for (var entry : refs.entrySet()) {
            var key = entry.getKey();
            var value = entry.getValue();
            if (key.isBlank() || loaded.containsKey(key) || !value.isJsonPrimitive()
                    || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Bad clip reference");
            var path = value.getAsString();
            if (path.length() > 512 || path.contains("..") || path.contains("//")
                    || !path.matches("[a-z0-9_.-]+:animations/[a-z0-9_./-]+[.]json")) {
                throw new IllegalArgumentException("Not a local animation resource");
            }
            checked.put(key, path);
        }
        references.putAll(checked);
        rates = variable;
    }

    private AnimationClip parse(String key, JsonObject data) {
        var clip = parser.parse(key, data);
        remember(key, data);
        loaded.put(key, clip);
        return clip;
    }

    void remember(String key, JsonObject data) {
        if (data.has("smooth_time") && data.get("smooth_time").isJsonPrimitive()
                && data.getAsJsonPrimitive("smooth_time").isNumber()) {
            float ms = data.get("smooth_time").getAsFloat();
            if (Float.isFinite(ms) && ms >= 0) blends.put(key, Math.min(ms / 50f, 20f));
        }
    }

    @Nullable AnimationClip get(String key) {
        var clip = loaded.get(key);
        if (clip != null) return clip;
        var path = references.get(key);
        if (path == null || failures.contains(key)) return null;
        try {
            return parse(key, reader.read(path));
        } catch (IOException | RuntimeException error) {
            // A missing file must not break an item render or trigger I/O every frame.
            failures.add(key);
            invalid.accept(path, key);
            return null;
        }
    }

    float blend(String name, float fallback) { return blends.getOrDefault(name, fallback); }

    // Opt in per library. Exact names, including literal '@' characters, always win.
    Playback playback(String key) {
        int marker = key.lastIndexOf('@');
        if (!rates || marker <= 0 || loaded.containsKey(key) || references.containsKey(key)) {
            return new Playback(key, 1f);
        }
        String name = key.substring(0, marker);
        String suffix = key.substring(marker + 1);
        if (!suffix.matches("[0-9]{1,2}([.][0-9]{1,9})?")) throw new IllegalArgumentException("Invalid rate");
        float rate = Float.parseFloat(suffix);
        if (!(rate > 0 && rate <= 16)) throw new IllegalArgumentException("Rate out of range");
        var clip = get(name);
        if (clip == null || rate != 1f && !clip.cues().isEmpty()) {
            throw new IllegalArgumentException("Cannot retime clip");
        }
        return new Playback(name, rate);
    }
}
