package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pers.neige.engine.common.nbt.NbtCompound;

/** Reads the authored player subset of a spec 2 directory once, while creating a model asset. */
final class YsmPlayerPack {
    @FunctionalInterface
    interface Resources { byte[] read(String id) throws IOException; }

    record Source(String manifest, String texture, double scale, JsonObject body, JsonObject animation,
                  Set<String> missingBones, Set<String> partial, Map<String, Boolean> choices) {}

    private static final Pattern TOKEN = Pattern.compile("'[^']*'|\\b(?:ysm|v)\\.[\\w.]+", Pattern.CASE_INSENSITIVE);
    private final String root;
    private final Resources resources;
    private final Set<String> opened = new HashSet<>();
    private final Set<String> missing = new LinkedHashSet<>(), partial = new LinkedHashSet<>();
    private final Map<String, Boolean> options = new LinkedHashMap<>();
    private final JsonObject clips = new JsonObject(), timelines = new JsonObject();
    private int remaining = 16 << 20;

    private YsmPlayerPack(String manifest, Resources resources) {
        require(manifest.matches("[a-z0-9_.-]+:[a-z0-9_./-]+/ysm\\.json"), "expected namespace:folder/ysm.json");
        checkPath(manifest.substring(0, manifest.indexOf(':')));
        checkPath(manifest.substring(manifest.indexOf(':') + 1));
        root = manifest.substring(0, manifest.lastIndexOf('/') + 1);
        this.resources = resources;
    }

    static Source load(NbtCompound preset, Resources resources) throws IOException {
        require(!preset.contains("geometry") && !preset.contains("animations") && !preset.contains("texture"),
            "ysm is exclusive with geometry, animations and texture");
        String id = preset.getString("ysm", "");
        return new YsmPlayerPack(id, resources).read(id, preset);
    }

    private static void require(boolean condition, String error) {
        if (!condition) throw new IllegalArgumentException("YSM " + error);
    }

    private static void checkPath(String path) {
        require(path.length() <= 512 && path.matches("[a-z0-9_./-]+"), "invalid resource name");
        for (String s : path.split("/", -1))
            require(!s.isEmpty() && !s.equals(".") && !s.equals(".."), "invalid resource path");
    }

    private JsonObject json(String path) throws IOException {
        checkPath(path);
        require(path.endsWith(".json") && opened.size() < 24 && opened.add(path), "invalid or repeated JSON " + path);
        byte[] data = resources.read(root + path);
        remaining -= data.length;
        require(remaining >= 0, "JSON budget exceeded");
        try {
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("YSM invalid JSON " + path, error);
        }
    }

    private Source read(String id, NbtCompound preset) throws IOException {
        JsonObject manifest = json("ysm.json");
        require(manifest.has("spec") && manifest.get("spec").equals(new JsonPrimitive(2)), "expected spec 2");
        JsonObject props = manifest.has("properties") ? manifest.getAsJsonObject("properties") : new JsonObject();
        JsonObject files = manifest.getAsJsonObject("files");
        JsonObject player = files.getAsJsonObject("player");
        JsonObject models = player.getAsJsonObject("model");
        JsonObject motion = player.getAsJsonObject("animation");
        double scale = props.has("height_scale") ? props.get("height_scale").getAsDouble() : .7;
        require(scale >= .001 && scale <= 64 && (!props.has("width_scale") ||
            props.get("width_scale").getAsDouble() == scale), "expected uniform scale");
        String texture = texture(player.getAsJsonArray("texture"), preset.getString("ysm-texture",
            props.has("default_texture") ? props.get("default_texture").getAsString() : ""));
        var overrides = preset.getCompound("ysm-options");
        require(!preset.contains("ysm-options") || overrides != null, "ysm-options must be a mapping");
        checkboxes(props, overrides);
        JsonObject body = geometry(models.get("main").getAsString(), false);
        Set<String> bones = names(body);
        for (String group : List.of("main", "arm", "extra"))
            if (motion.has(group)) readTracks(motion.get(group).getAsString(), bones, false);
        require(clips.has("idle"), "no playable idle");
        JsonObject out = new JsonObject();
        out.add("animations", clips);
        JsonObject profile = new JsonObject();
        profile.addProperty("version", 2);
        profile.add("timelines", timelines);
        out.add("neigeengine:player_motion", profile);
        if (models.has("arm") || motion.has("fp_arm")) {
            JsonObject arms = models.has("arm") ? geometry(models.get("arm").getAsString(), true) : body;
            Set<String> armNames = names(arms);
            if (motion.has("fp_arm")) readTracks(motion.get("fp_arm").getAsString(), armNames, true);
            JsonObject view = new JsonObject();
            view.addProperty("version", 1);
            if (arms != body) view.add("geometry", arms);
            for (String side : List.of("Left", "Right")) {
                JsonObject key = new JsonObject();
                key.addProperty("bone", side + "Arm");
                if (clips.has("fp.idle")) key.addProperty("clip", "fp.idle");
                else if (clips.has("fp.parallel0")) key.addProperty("clip", "fp.parallel0");
                view.add(side.toLowerCase(Locale.ROOT), key);
            }
            out.add("neigeengine:first_person", view);
        }
        if (player.has("animation_controllers")) {
            for (JsonElement path : player.getAsJsonArray("animation_controllers")) {
                JsonObject controls = json(path.getAsString()).getAsJsonObject("animation_controllers");
                for (var entry : controls.entrySet()) {
                    JsonObject states = entry.getValue().getAsJsonObject().getAsJsonObject("states");
                    if (states == null || states.size() != 1 || !states.has("default")
                        || !states.getAsJsonObject("default").toString().equals("{\"animations\":[]}"))
                        partial.add("custom controllers");
                }
            }
        }
        for (String group : motion.keySet())
            if (!Set.of("main", "arm", "extra", "fp_arm").contains(group)) partial.add("mod-specific tracks");
        for (String group : files.keySet()) if (!group.equals("player")) partial.add("non-player resources");
        if (preset.getBoolean("ysm-grip", true)) hands(bones, out);
        wheel(props, out);
        return new Source(id, texture, scale, body, out, Set.copyOf(missing), Set.copyOf(partial), Map.copyOf(options));
    }

    // Vanilla third-person display transforms, expressed in the local axes of the default player palms.
    // Each bow carries both its grip and the string pixel. PlayerRig measures the draw against the other palm.
    private static JsonObject equipment(boolean right) {
        JsonObject items = JsonParser.parseString(right ? """
            {
                "sword":{"hold":{"grip":[0,-1.327186,1.439327]}},
                "minecraft:bow":{"hold":{"grip":[-0.851386,-2.399308,-0.089105],"rotation":[174.924415,-0.867172,-170.037289]},"using":{"grip":[-0.851386,-2.399308,-0.089105],"rotation":[174.924415,-0.867172,-170.037289],"support":[-0.966963,-3.074853,7.516832],"draw_ticks":20}},
                "minecraft:shield":{"hold":{"grip":[0,-2,4],"rotation":[-172.201403,-15.859494,177.856546],"scale":0.95},"using":{"grip":[-0.46572,-3.456108,1.142399],"rotation":[136.565185,63.380951,-95.657305],"scale":0.95}}
            }
            """ : """
            {
                "sword":{"hold":{"grip":[0,-1.327186,1.439327]}},
                "minecraft:bow":{"hold":{"grip":[0.851386,-2.399308,-0.089105],"rotation":[174.924415,0.867172,170.037289]},"using":{"grip":[0.851386,-2.399308,-0.089105],"rotation":[174.924415,0.867172,170.037289],"support":[0.966963,-3.074853,7.516832],"draw_ticks":20}},
                "minecraft:shield":{"hold":{"grip":[0,-2,4],"rotation":[-172.201403,15.859494,-177.856546],"scale":0.95},"using":{"grip":[-0.033355,-2.674728,0.86102],"rotation":[136.56518,-63.380935,95.657315],"scale":0.95}}
            }
            """).getAsJsonObject();
        var sword = items.remove("sword");
        for (String material : List.of("wooden", "stone", "golden", "iron", "copper", "diamond", "netherite"))
            items.add("minecraft:" + material + "_sword", sword);
        return items;
    }

    private static void hands(Set<String> bones, JsonObject out) {
        JsonObject anchors = new JsonObject(), rig = new JsonObject();
        for (String side : List.of("Right", "Left")) {
            if (!bones.contains(side + "Hand") || !bones.contains(side + "HandLocator")) continue;
            String key = side.toLowerCase(Locale.ROOT);
            JsonObject palm = new JsonObject(), hand = new JsonObject();
            palm.addProperty("bone", side + "Hand");
            palm.add("rotation", JsonParser.parseString("[90,180,0]"));
            anchors.add(key + "_palm", palm);
            // The item marker has its own reveal, translation, roll and scale. The opposite
            // palm remains a separate string contact even when its marker is hidden.
            JsonObject bow = palm.deepCopy();
            bow.addProperty("bone", side + "HandLocator");
            anchors.add(key + "_bow", bow);
            hand.addProperty("anchor", key + "_palm");
            hand.add("items", equipment(side.equals("Right")));
            rig.add(key, hand);
        }
        if (anchors.size() == 0) return;
        rig.addProperty("version", 1);
        rig.add("anchors", anchors);
        out.add("neigeengine:player_rig", rig);
    }

    private String texture(JsonArray textures, String selected) {
        String result = null;
        require(textures != null && textures.size() > 0 && textures.size() <= 128, "invalid textures");
        for (JsonElement item : textures) {
            if (!item.isJsonPrimitive()) { partial.add("material layers"); continue; }
            String path = item.getAsString();
            if (!path.endsWith(".png")) continue;
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
            if (!selected.isEmpty() && !selected.equals(name)) continue;
            checkPath(path);
            require(result == null, "ambiguous texture");
            result = root + path;
            if (selected.isEmpty()) break;
        }
        require(result != null, "missing texture " + selected);
        return result;
    }

    private void checkboxes(JsonObject props, NbtCompound overrides) {
        if (!props.has("extra_animation_buttons")) {
            require(overrides == null || overrides.values().isEmpty(), "no options declared");
            return;
        }
        partial.add("button UI");
        Set<String> allowed = new HashSet<>();
        for (var row : props.getAsJsonArray("extra_animation_buttons")) {
            var button = row.getAsJsonObject();
            if (!button.has("config_forms")) continue;
            for (var field : button.getAsJsonArray("config_forms")) {
                var f = field.getAsJsonObject();
                if (!f.has("type") || !f.get("type").getAsString().equals("checkbox")) continue;
                String key = f.get("value").getAsString();
                if (key.matches("v\\.[a-z0-9_]{1,64}")) allowed.add(key.substring(2));
            }
        }
        if (overrides == null) return;
        require(overrides.values().size() <= 32, "checkbox limit");
        var supplied = overrides.toJava();
        for (String key : supplied.keySet()) {
            require(allowed.contains(key), "unknown checkbox " + key);
            String value = String.valueOf(supplied.get(key)).toLowerCase(Locale.ROOT);
            require(Set.of("true","false","0","1").contains(value), "expected boolean " + key);
            options.put("v." + key, value.equals("true") || value.equals("1"));
        }
    }

    private void wheel(JsonObject props, JsonObject out) {
        if (!props.has("extra_animation")) return;
        JsonArray emotes = new JsonArray();
        for (var entry : props.getAsJsonObject("extra_animation").entrySet()) {
            String name = entry.getKey();
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsString().isEmpty()
                || !name.matches("extra[0-9]+") || !clips.has(name) || emotes.size() == 16) {
                partial.add("additional wheel items");
                continue;
            }
            JsonObject clip = clips.getAsJsonObject(name), slot = new JsonObject();
            double seconds = clip.has("animation_length") ? clip.get("animation_length").getAsDouble() : 1;
            slot.addProperty("clip", name);
            slot.addProperty("duration_ticks", clip.has("loop") && clip.get("loop").getAsBoolean()
                ? 200 : Math.max(1, Math.min(1200, Math.round(seconds * 20))));
            slot.addProperty("blend_ticks", 2);
            slot.addProperty("cancel_when", "moving || using || attack || hurt || ride || sleep");
            emotes.add(slot);
        }
        if (emotes.size() == 0) return;
        var data = new JsonObject();
        data.addProperty("version", 1);
        data.add("controllers", new JsonArray());
        data.add("emotes", emotes);
        out.add("neigeengine:player_controllers", data);
    }

    private static Set<String> names(JsonObject geo) {
        Set<String> names = new HashSet<>();
        for (var bone : geo.getAsJsonArray("bones")) {
            String name = bone.getAsJsonObject().get("name").getAsString();
            require(!name.isBlank() && names.add(name), "empty or duplicate bone");
        }
        return names;
    }

    private JsonObject geometry(String path, boolean first) throws IOException {
        var shapes = json(path).getAsJsonArray("minecraft:geometry");
        require(shapes != null && shapes.size() == 1, "expected one model in " + path);
        var shape = shapes.get(0).getAsJsonObject();
        for (String key : List.of("texture_width", "texture_height")) {
            double size = shape.getAsJsonObject("description").get(key).getAsDouble();
            require(size > 0 && size <= 8192, "invalid " + key);
        }
        var bones = shape.getAsJsonArray("bones");
        require(bones.size() <= 1024, "bone budget");
        int count = 0;
        for (var element : bones) {
            var bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            orient(bone);
            if (bone.has("locators")) for (var entry : bone.getAsJsonObject("locators").entrySet()) {
                var loc = entry.getValue();
                if (loc.isJsonArray()) flip(loc.getAsJsonArray(), false);
                else {
                    var marker = loc.getAsJsonObject();
                    flip(marker.getAsJsonArray("offset"), false);
                    if (marker.has("rotation")) flip(marker.getAsJsonArray("rotation"), true);
                }
            }
            boolean marker = name.equals("RightHandLocator") || name.equals("LeftHandLocator");
            if (!first && marker && bone.has("pivot")) {
                if (!bone.has("locators")) bone.add("locators", new JsonObject());
                var points = bone.getAsJsonObject("locators");
                if (!points.has(name)) {
                    JsonObject anchor = new JsonObject();
                    anchor.add("offset", bone.get("pivot").deepCopy());
                    anchor.add("rotation", JsonParser.parseString("[-90,180,0]"));
                    points.add(name, anchor);
                }
            }
            if (!bone.has("cubes")) continue;
            var cubes = bone.getAsJsonArray("cubes");
            if (first && marker && cubes.size() == 1 &&
                cubes.get(0).getAsJsonObject().get("size").equals(JsonParser.parseString("[1,1,1]"))) {
                bone.remove("cubes");
                continue;
            }
            require((count += cubes.size()) <= 8192, "cube budget");
            for (var data : cubes) {
                JsonObject cube = data.getAsJsonObject();
                orient(cube);
                var origin = cube.getAsJsonArray("origin");
                origin.set(0, new JsonPrimitive(-origin.get(0).getAsDouble() - cube.getAsJsonArray("size").get(0).getAsDouble()));
                if (!cube.get("uv").isJsonObject()) continue;
                for (var entry : cube.getAsJsonObject("uv").entrySet()) {
                    var face = entry.getValue().getAsJsonObject();
                    require(!face.has("uv_rotation") || face.get("uv_rotation").getAsDouble() == 0, "rotated UV");
                    if (!(entry.getKey().equals("up") || entry.getKey().equals("down")) || !face.has("uv_size")) continue;
                    var uv = face.getAsJsonArray("uv");
                    var size = face.getAsJsonArray("uv_size");
                    for (int i = 0; i < 2; ++i) {
                        double span = size.get(i).getAsDouble();
                        uv.set(i, new JsonPrimitive(uv.get(i).getAsDouble() + span));
                        size.set(i, new JsonPrimitive(-span));
                    }
                }
            }
        }
        return shape;
    }

    private void orient(JsonObject node) {
        require(!node.has("mirror") || !node.get("mirror").getAsBoolean(), "mirrored UV");
        if (node.has("pivot")) flip(node.getAsJsonArray("pivot"), false);
        if (node.has("rotation")) flip(node.getAsJsonArray("rotation"), true);
    }

    private void flip(JsonArray vector, boolean rotation) {
        require(vector.size() == 3, "expected vector");
        for (int i = 0; i < (rotation ? 2 : 1); i++) {
            var axis = vector.get(i).getAsJsonPrimitive();
            if (axis.isNumber()) vector.set(i, new JsonPrimitive(-axis.getAsDouble()));
            else {
                var s = axis.getAsString().strip().replaceFirst(";+$", "");
                require(!s.contains(";"), "multi-statement inverted axis");
                vector.set(i, new JsonPrimitive("-(" + s + ")"));
            }
        }
    }

    private String expression(String expr) {
        require(expr.length() <= 1024, "expression limit");
        String result = TOKEN.matcher(expr).replaceAll(m -> Matcher.quoteReplacement(switch (m.group().toLowerCase(Locale.ROOT)) {
            case "ysm.head_yaw" -> "math.min_angle(q.head_y_rotation-q.body_y_rotation)";
            case "ysm.head_pitch" -> "q.head_x_rotation";
            case "ysm.elytra_rot_z" -> {
                partial.add("estimated elytra roll");
                yield "math.clamp(-0.08*q.yaw_speed,-45,45)";
            }
            case "ysm.second_order" -> "math.second_order";
            default -> {
                String key = m.group().toLowerCase(Locale.ROOT);
                require(!key.startsWith("ysm."), "unsupported expression " + key);
                if (options.containsKey(key)) {
                    String tail = expr.substring(m.end()).stripLeading();
                    require(!tail.startsWith("=") || tail.startsWith("=="), "assignment to preset checkbox " + key);
                    yield options.get(key) ? "1" : "0";
                }
                yield m.group();
            }
        }));
        require(result.length() <= 1024, "translated expression limit");
        return result;
    }

    private JsonElement track(JsonElement value, String channel, int depth) {
        require(depth <= 4, "nested keyframes");
        if (value.isJsonObject()) {
            for (var entry : value.getAsJsonObject().entrySet())
                if (!entry.getKey().equals("lerp_mode")) entry.setValue(track(entry.getValue(), channel, depth + 1));
            return value;
        }
        boolean transform = channel.equals("rotation") || channel.equals("position");
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString())
            value = new JsonPrimitive(expression(value.getAsString()));
        if (!transform && !value.isJsonArray()) return value;
        JsonArray axes;
        if (value.isJsonArray()) {
            axes = value.getAsJsonArray();
            require(axes.size() == 3, "invalid vector");
            for (int i = 0; i < 3; i++) {
                var v = axes.get(i).getAsJsonPrimitive();
                if (v.isString()) axes.set(i, new JsonPrimitive(expression(v.getAsString())));
            }
        } else {
            axes = new JsonArray();
            for (int i = 0; i < 3; i++) axes.add(value);
        }
        if (transform) flip(axes, channel.equals("rotation"));
        return axes;
    }

    private void readTracks(String path, Set<String> names, boolean first) throws IOException {
        var animations = json(path).getAsJsonObject("animations");
        require(animations.size() <= 512, "too many animations");
        for (var row : animations.entrySet()) {
            JsonObject input = row.getValue().getAsJsonObject();
            if (!input.has("bones")) continue;
            String name = (first ? "fp." : "") + row.getKey();
            require(!name.isBlank() && name.length() <= 128 && !clips.has(name) && clips.size() < 512, "duplicate or invalid clip " + name);
            JsonObject used = new JsonObject();
            for (var entry : input.getAsJsonObject("bones").entrySet()) {
                if (!names.contains(entry.getKey())) {
                    if (missing.size() < 32) missing.add(entry.getKey().substring(0, Math.min(96, entry.getKey().length())));
                    continue;
                }
                var channels = entry.getValue().getAsJsonObject();
                for (var channel : channels.entrySet()) {
                    require(Set.of("rotation", "position", "scale", "visible").contains(channel.getKey()), "unknown channel");
                    channel.setValue(track(channel.getValue(), channel.getKey(), 0));
                }
                if (channels.size() != 0) used.add(entry.getKey(), channels);
            }
            if (used.size() == 0) continue;
            JsonObject clip = new JsonObject();
            clip.add("bones", used);
            for (String key : List.of("loop", "animation_length")) if (input.has(key)) clip.add(key, input.get(key));
            for (String key : input.keySet()) if (!Set.of("loop","animation_length","bones","timeline").contains(key))
                partial.add("additional animation properties");
            clips.add(name, clip);
            if (!input.has("timeline")) continue;
            if (!name.startsWith("swing")) { partial.add("non-swing timeline"); continue; }
            JsonObject points = new JsonObject();
            for (var frame : input.getAsJsonObject("timeline").entrySet()) {
                JsonArray lines = new JsonArray();
                var value = frame.getValue();
                if (value.isJsonArray()) for (var line : value.getAsJsonArray()) lines.add(expression(line.getAsString()));
                else lines.add(expression(value.getAsString()));
                points.add(frame.getKey(), lines);
            }
            timelines.add(name, points);
        }
    }
}
