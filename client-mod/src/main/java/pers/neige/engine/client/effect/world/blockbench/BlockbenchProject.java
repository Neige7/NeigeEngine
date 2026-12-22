package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.ModelExpressions;

import static pers.neige.engine.client.effect.AnimationClip.vector;

/** Converts an uncompressed Generic Model to ordinary model-space quads and numeric clips at load time. */
public final class BlockbenchProject {
    public static final int MAX_BYTES = 16 << 20;
    public record Joint(@NonNull String name, @Nullable String parent, @NonNull Vector3f pivot,
                        @NonNull Vector3f rotation, float @NonNull [] faces) {}
    public record Marker(@NonNull String joint, @NonNull Vector3f position, @NonNull Vector3f rotation) {}
    public final @NonNull List<Joint> joints = new ArrayList<>();
    public final @NonNull Map<String, Marker> markers = new HashMap<>();
    public final @NonNull Map<String, Skin> skins = new HashMap<>();
    public final @NonNull Map<String, TextureSheet.Surface[]> surfaces = new HashMap<>();
    public final @NonNull Map<String, AnimationClip> clips;
    public final @NonNull TextureSheet sheet;
    public final @NonNull ModelExpressions expressions;
    public final @NonNull List<String> warnings = new ArrayList<>();

    @FunctionalInterface
    public interface PngSource {
        byte @NonNull [] read(@NonNull String path) throws IOException;
    }

    public BlockbenchProject(byte @NonNull [] file, @NonNull String resource, @NonNull String override,
                             @NonNull PngSource source, int maxBones, int maxCubes) throws IOException {
        if (file.length > MAX_BYTES) throw new IllegalArgumentException("project exceeds 16 MiB");
        val root = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
        expressions = new ModelExpressions(root, warnings::add);
        val meta = root.getAsJsonObject("meta");
        if (!"free".equals(text(meta, "model_format", ""))) throw new IllegalArgumentException("expected Generic Model (free)");
        val version = text(meta, "format_version", "");
        if (!version.matches("[45](\\.\\d+){0,2}")) throw new IllegalArgumentException("expected format_version 4.x or 5.x");
        boolean legacy = version.startsWith("4");
        int minor = version.contains(".") ? Integer.parseInt(version.split("\\.")[1]) : 0;
        sheet = new TextureSheet(root, resource, override, source, legacy && minor < 10, warnings);
        val geometry = new Geometry(sheet, maxCubes, flag(meta, "box_uv", false), legacy && minor < 5);
        val tree = new Tree(geometry, maxBones, index(array(root, "elements")), index(array(root, "groups")));
        tree.visit(root.getAsJsonArray("outliner"), null, null, 0);
        if (geometry.faceCount() == 0) throw new IllegalArgumentException("no visible faces");
        sheet.pack();
        for (val joint : joints) {
            val surface = geometry.remap(joint.faces());
            if (surface != null) surfaces.put(joint.name(), surface);
        }
        if (root.has("animations") && !root.get("animations").isJsonArray()) {
            warnings.add("animations (expected an array)");
            clips = Map.of();
        } else clips = Animations.read(array(root, "animations"), tree.names, legacy, warnings);
    }

    // UUID references belong to one parent only. Resolve the outline before interpreting animation targets.
    private final class Tree {
        private final @NonNull Geometry geometry;
        private final int maxBones;
        private final @NonNull Map<String, JsonObject> elements, groups;
        private final @NonNull Set<String> visited = new HashSet<>();
        private final @NonNull Map<String, String> names = new LinkedHashMap<>();
        private final @NonNull Set<String> jointNames = new HashSet<>();

        Tree(@NonNull Geometry geometry, int maxBones, @NonNull Map<String, JsonObject> elements,
             @NonNull Map<String, JsonObject> groups) {
            this.geometry = geometry;
            this.maxBones = maxBones;
            this.elements = elements;
            this.groups = groups;
        }

        void visit(@NonNull JsonArray children, @Nullable JsonObject group, @Nullable String parent, int depth) throws IOException {
            if (depth > 64) throw new IllegalArgumentException("outliner exceeds 64 levels");
            String name = group == null ? "$root" : names.get(group.get("uuid").getAsString());
            val skin = group != null && "armature".equals(text(group, "type", "")) ? new Skin() : null;
            val parts = new ArrayList<JsonObject>();
            for (val child : children) {
                val node = child.isJsonObject() ? child.getAsJsonObject() : null;
                val uuid = node == null ? child.getAsString() : node.get("uuid").getAsString();
                if (uuid.isBlank() || !visited.add(uuid)) throw new IllegalArgumentException("repeated outliner UUID");
                val element = elements.get(uuid);
                if (element != null && "armature_bone".equals(text(element, "type", ""))) {
                    if (skin == null) throw new IllegalArgumentException("bone outside armature");
                    bone(skin, element, node, -1, depth + 1);
                } else if (node != null) {
                    val definition = groups.getOrDefault(uuid, element == null ? node : element);
                    if (!visible(definition)) continue;
                    register(definition);
                    visit(array(node, "children"), definition, group == null ? null : name, depth + 1);
                } else {
                    if (element == null) throw new IllegalArgumentException("outliner references missing element");
                    if (!visible(element)) continue;
                    switch (text(element, "type", "cube")) {
                        case "locator" -> {
                            val id = text(element, "name", "");
                            val position = element.has("position") ? element.get("position") : element.get("from");
                            if (id.isBlank() || markers.size() >= 512 || markers.put(id, new Marker(name,
                                vector(position, 0), vector(element.get("rotation"), 0))) != null) {
                                throw new IllegalArgumentException("empty, duplicate or excessive locators");
                            }
                        }
                        case "cube", "mesh" -> parts.add(element);
                        case "null_object", "bounding_box" -> { /* editor helpers */ }
                        default -> throw new IllegalArgumentException("unsupported element type");
                    }
                }
            }
            if (group != null || !parts.isEmpty() || markers.values().stream().anyMatch(m -> m.joint().equals("$root"))) {
                joints.add(new Joint(name, parent, group == null ? new Vector3f() : vector(group.get("origin"), 0),
                    group == null ? new Vector3f() : vector(group.get("rotation"), 0), geometry.bake(parts, skin)));
                if (skin != null && skin.finish()) skins.put(name, skin);
            }
        }

        private @NonNull String register(@NonNull JsonObject definition) {
            val label = text(definition, "name", "");
            if (label.isBlank() || label.equals("$root") || !jointNames.add(label)) {
                throw new IllegalArgumentException("empty, reserved or duplicate group name");
            }
            if (names.size() >= maxBones) throw new IllegalArgumentException("too many groups");
            names.put(definition.get("uuid").getAsString(), label);
            return label;
        }

        private void bone(@NonNull Skin skin, @NonNull JsonObject definition, @Nullable JsonObject node,
                          int parent, int depth) {
            if (depth > 64) throw new IllegalArgumentException("armature exceeds 64 levels");
            int index = skin.add(register(definition), definition, parent);
            for (val child : array(node == null ? definition : node, "children")) {
                val sub = child.isJsonObject() ? child.getAsJsonObject() : null;
                val id = sub == null ? child.getAsString() : sub.get("uuid").getAsString();
                val part = elements.get(id);
                if (!visited.add(id) || part == null || !"armature_bone".equals(text(part, "type", ""))) {
                    throw new IllegalArgumentException("invalid armature child");
                }
                bone(skin, part, sub, index, depth + 1);
            }
        }
    }

    private static @NonNull Map<String, JsonObject> index(@NonNull JsonArray entries) {
        val result = new HashMap<String, JsonObject>();
        for (val entry : entries) {
            val definition = entry.getAsJsonObject();
            if (result.put(definition.get("uuid").getAsString(), definition) != null) {
                throw new IllegalArgumentException("duplicate definition UUID");
            }
        }
        return result;
    }

    private static boolean visible(@NonNull JsonObject object) {
        return flag(object, "export", true) && flag(object, "visibility", true);
    }

    static boolean flag(@NonNull JsonObject object, @NonNull String key, boolean fallback) {
        return object.has(key) ? object.get(key).getAsBoolean() : fallback;
    }

    static @NonNull JsonArray array(@NonNull JsonObject object, @NonNull String key) {
        return object.has(key) ? object.getAsJsonArray(key) : new JsonArray();
    }

    static @NonNull String text(@NonNull JsonObject object, @NonNull String key, @NonNull String fallback) {
        val element = object.get(key);
        return element == null || element.isJsonNull() ? fallback : element.getAsString();
    }
}
