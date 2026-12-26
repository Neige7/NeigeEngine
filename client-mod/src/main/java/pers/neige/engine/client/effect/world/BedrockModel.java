package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.ModelExpressions;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.client.effect.Molang;
import pers.neige.engine.client.effect.screen.BloomSettings;
import pers.neige.engine.client.effect.screen.EntityGlow;
import pers.neige.engine.client.effect.world.blockbench.BlockbenchProject;
import pers.neige.engine.client.effect.world.blockbench.Skin;
import pers.neige.engine.client.effect.world.blockbench.TextureSheet;
import pers.neige.engine.common.nbt.NbtCompound;

import static pers.neige.engine.client.effect.AnimationClip.number;
import static pers.neige.engine.client.effect.AnimationClip.vector;

/** Shared skeleton and quad renderer. All formats bake coordinates once in model pixels. */
public final class BedrockModel implements EffectAsset {
    private static final @NonNull BedrockModelLimits LIMITS = BedrockModelLimits.read(System.getProperties());
    private static final float RAD = (float) (Math.PI / 180);
    private record Bone(@NonNull String name, @NonNull Vector3f pivot, @NonNull Vector3f rotation,
                        @NonNull List<float[]> cubes, @NonNull List<Bone> children, @Nullable Skin skin,
                        TextureSheet.Surface @Nullable [] surfaces, boolean glow) {}
    private record Locator(@NonNull List<Bone> chain, @NonNull Vector3f offset, @NonNull Vector3f rotation) {}

    private final @NonNull List<Bone> roots = new ArrayList<>();
    private final @NonNull Map<String, AnimationClip> clips = new HashMap<>();
    final @NonNull ClipLibrary library = new ClipLibrary(clips,
        path -> com.google.gson.JsonParser.parseString(new String(bytes(path), java.nio.charset.StandardCharsets.UTF_8))
            .getAsJsonObject(), this::referencedClip, (path, key) -> warn(path, key + " (invalid reference)"));
    private @NonNull Map<String, Bone> clipBones = Map.of();
    private final @NonNull Map<String, Locator> locators = new HashMap<>();
    private final @NonNull Set<String> names;
    private final @NonNull Map<String, String> parents = new HashMap<>();
    private final @NonNull Identifier texture;
    private final @Nullable BlockbenchAtlas atlas;
    private @Nullable Identifier emissive;
    private final float intensity;
    private @Nullable BloomSettings bloom;
    private @Nullable Identifier bloomMask;
    private int bloomVertices;
    private boolean dynamic, global, animated;
    final @NonNull Set<String> inputs = new java.util.HashSet<>();
    final @NonNull Map<String, Object> constants = new HashMap<>();
    boolean frameTimes;
    private boolean orientations;
    private final @NonNull ModelExpressions expressions;
    private int warnings;
    PlayerMotion.@Nullable Profile motion;
    PlayerControllers.@Nullable Profile controls;
    PlayerDynamics.@Nullable Profile dynamics;
    @Nullable PlayerRig rig;
    private record Arm(FirstPersonArms.Side side, List<Bone> bones, @Nullable AnimationClip clip) {}
    private @Nullable Arm rightArm, leftArm;
    private final float scale;
    private @Nullable String manifest;

    boolean ysmGrips() { return manifest != null && rig != null; }
    private Set<String> missingBones = Set.of(), partial = Set.of();
    private Map<String, Boolean> options = Map.of();

    NbtCompound playerPreset(NbtCompound preset) {
        if (manifest == null) return preset;
        var out = new NbtCompound();
        preset.values().forEach(out::putTag);
        if (!out.contains("clip")) out.putString("clip", "idle");
        if (!out.contains("blend-ticks")) out.putInt("blend-ticks", 2);
        if (!out.contains("main-hand") && hasLocator("RightHandLocator")) out.putString("main-hand", "RightHandLocator");
        if (!out.contains("off-hand") && hasLocator("LeftHandLocator")) out.putString("off-hand", "LeftHandLocator");
        if (!out.contains("state-clips")) {
            var states = new NbtCompound();
            for (String name : List.of("idle", "walk", "sneak", "jump", "fall", "land", "swim", "ride", "climb"))
                if (clips.containsKey(name)) states.putString(name, name);
            if (clips.containsKey("run")) states.putString("sprint", "run");
            if (clips.containsKey("jump")) states.putString("air", "jump");
            if (clips.containsKey("attacked")) states.putString("hurt", "attacked");
            out.putCompound("state-clips", states);
        }
        return out;
    }

    void describeSource(JsonObject item) {
        if (manifest == null) {
            item.addProperty("model-format", atlas == null ? "bedrock" : "blockbench");
            return;
        }
        item.addProperty("model-format", "ysm");
        item.addProperty("ysm-manifest", manifest);
        item.addProperty("ysm-bones", names.size());
        item.addProperty("ysm-clips", clips.size());
        item.addProperty("ysm-missing", String.join(", ", missingBones));
        item.addProperty("ysm-partial", String.join(", ", partial));
        var values = new JsonObject();
        options.forEach(values::addProperty);
        item.add("ysm-options", values);
    }
    private static final @NonNull ThreadLocal<ModelTransforms> TRANSFORMS = ThreadLocal.withInitial(ModelTransforms::new);
    private static final @NonNull ThreadLocal<Matrix4fStack> MATRICES = ThreadLocal.withInitial(() -> new Matrix4fStack(65));

    BedrockModel(@NonNull NbtCompound config) throws IOException {
        intensity = (float) config.getDouble("emissive-intensity", 1);
        if (!(intensity >= 0 && intensity <= 1)) throw new IOException("Invalid emissive intensity");
        YsmPlayerPack.Source player = null;
        if (config.contains("ysm")) {
            try {
                player = YsmPlayerPack.load(config, BedrockModel::bytes);
                manifest = player.manifest();
                missingBones = player.missingBones();
                partial = player.partial();
                options = player.choices();
            } catch (IOException | RuntimeException invalid) {
                org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("YSM player {} - {}",
                    config.getString("ysm", ""), invalid.toString());
                throw invalid;
            }
        }
        scale = (float) Math.clamp(config.getDouble("scale", player == null ? 1 : player.scale()), 0.001, 64) / 16;
        val resource = player == null ? config.getString("geometry", "") : player.manifest();
        try {
            bloom = BloomSettings.read(config);
        } catch (IllegalArgumentException invalid) {
            warn(resource, "bloom disabled (" + invalid.getMessage() + ")");
        }
        if (resource.endsWith(".bbmodel")) {
            try {
                val project = new BlockbenchProject(bytes(resource), resource, config.getString("texture", ""),
                    BedrockModel::bytes, LIMITS.bones(), LIMITS.cubes());
                val bones = new LinkedHashMap<String, Bone>();
                for (val joint : project.joints) {
                    val surfaces = project.surfaces.get(joint.name());
                    bones.put(joint.name(), new Bone(joint.name(), joint.pivot(), joint.rotation(),
                        joint.faces().length == 0 ? List.of() : List.of(joint.faces()), new ArrayList<>(),
                        project.skins.get(joint.name()), surfaces,
                        surfaces != null && java.util.Arrays.stream(surfaces).anyMatch(s -> s != null && s.glow())));
                    if (joint.parent() != null) parents.put(joint.name(), joint.parent());
                }
                link(bones);
                val all = new java.util.HashSet<>(bones.keySet());
                project.skins.forEach((joint, skin) -> {
                    for (val bone : skin.bones) {
                        all.add(bone.name());
                        parents.put(bone.name(), bone.parent() < 0 ? joint : skin.bones.get(bone.parent()).name());
                    }
                });
                names = Set.copyOf(all);
                project.markers.forEach((id, point) -> locator(bones, point.joint(), id, point.position(), point.rotation()));
                clips.putAll(project.clips);
                expressions = project.expressions;
                animations(config, bones, null);
                bindGeometry(bones);
                atlas = new BlockbenchAtlas(project.sheet);
                for (val warning : project.warnings) warn(resource, warning);
                texture = atlas.id;
                animated = project.sheet.animated;
                if (project.sheet.emissive) emissive = texture;
            } catch (IOException | RuntimeException error) {
                val reason = error.getClass() == IllegalArgumentException.class ? error.getMessage() : error.getClass().getSimpleName();
                org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("Blockbench model {} - {}", resource, reason);
                throw new IllegalArgumentException("Cannot load Blockbench model " + resource, error);
            }
            return;
        }
        atlas = null;
        texture = Identifier.parse(player == null ? config.getString("texture", "") : player.texture());
        val override = config.getString("emissive", "");
        if (!override.isEmpty()) {
            emissive = Identifier.parse(override);
            if (Minecraft.getInstance().getResourceManager().getResource(emissive).isEmpty()) {
                throw new IOException("Missing emissive layer");
            }
        } else if (texture.getPath().endsWith(".png")) {
            val mask = Identifier.fromNamespaceAndPath(texture.getNamespace(),
                texture.getPath().substring(0, texture.getPath().length() - 4) + "_e.png");
            if (Minecraft.getInstance().getResourceManager().getResource(mask).isPresent()) emissive = mask;
        }
        if (bloom != null && texture.getPath().endsWith(".png")) {
            val mask = Identifier.fromNamespaceAndPath(texture.getNamespace(),
                texture.getPath().substring(0, texture.getPath().length() - 4) + "_bloom.png");
            if (Minecraft.getInstance().getResourceManager().getResource(mask).isPresent()) bloomMask = mask;
        }
        val source = player == null ? EffectAsset.read(resource) : new JsonObject();
        expressions = new ModelExpressions(source, field -> warn(resource, field));
        val geometry = player == null ? source.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject() : player.body();
        val desc = geometry.getAsJsonObject("description");
        float width = number(desc.get("texture_width")), height = number(desc.get("texture_height"));
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Texture size");
        val entries = geometry.getAsJsonArray("bones");
        names = LIMITS.validate(resource, entries);
        val bones = bakeBones(entries, width, height, parents);
        link(bones);
        for (val item : entries) {
            val json = item.getAsJsonObject();
            if (!json.has("locators")) continue;
            for (val entry : json.getAsJsonObject("locators").entrySet()) {
                val value = entry.getValue();
                val offset = value.isJsonArray() ? value : value.getAsJsonObject().get("offset");
                val rotation = value.isJsonArray() ? null : value.getAsJsonObject().get("rotation");
                locator(bones, json.get("name").getAsString(), entry.getKey(), vector(offset, 0), vector(rotation, 0));
            }
        }
        animations(config, bones, player);
        bindGeometry(bones);
    }

    private static @NonNull Map<String, Float> xyz(@NonNull Vector3f point) {
        return Map.of("x", point.x, "y", point.y, "z", point.z);
    }

    private static @NonNull List<Float> axes(@NonNull Vector3f point) {
        return List.of(point.x, point.y, point.z);
    }

    private static @NonNull Object bounds(@NonNull Bone bone) {
        val min = new Vector3f(Float.POSITIVE_INFINITY);
        val max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (val mesh : bone.cubes) for (int face = 0; face < mesh.length; face += FACE_FLOATS) {
            for (int i = face + 3; i < face + FACE_FLOATS; i += 5) {
                val vertex = new Vector3f(mesh[i], mesh[i + 1], mesh[i + 2]);
                min.min(vertex);
                max.max(vertex);
            }
        }
        return Map.of("min", xyz(min.isFinite() ? min : bone.pivot), "max", xyz(max.isFinite() ? max : bone.pivot));
    }

    private void bindGeometry(@NonNull Map<String, Bone> bones) {
        clipBones = bones;
        // Reserve whole models, including any faces hidden by the current animation.
        if (bloom != null) for (val bone : bones.values()) {
            for (val mesh : bone.cubes) bloomVertices += mesh.length / FACE_FLOATS * 4;
        }
        expressions.bind(inputs, constants);
        for (val key : inputs) {
            if (key.endsWith("_frame_time")) frameTimes = true;
            if (key.equals("q.bone_orientation_trs") || key.equals("q.bone_orientation_matrix")) orientations = true;
            val table = new HashMap<String, Object>();
            switch (key) {
                case "q.bone_origin" -> bones.forEach((name, bone) -> table.put(name, xyz(bone.pivot)));
                case "q.bone_rotation" -> bones.forEach((name, bone) -> table.put(name, xyz(bone.rotation)));
                case "q.bone_aabb" -> bones.forEach((name, bone) -> table.put(name, bounds(bone)));
                case "q.get_default_bone_pivot" -> bones.forEach((name, bone) -> table.put(name, axes(bone.pivot)));
                case "q.get_locator_offset", "q.get_root_locator_offset" ->
                    locators.forEach((name, locator) -> table.put(name, axes(locator.offset)));
                default -> { continue; }
            }
            constants.put(key, table);
        }
    }

    private Molang.@NonNull Context context(@NonNull ModelPose pose) {
        Molang.Context context;
        if (pose.variables() != null || constants.isEmpty()) context = pose.context();
        else {
            val variables = new Molang.Variables();
            variables.bind(constants);
            context = new Molang.Context(Molang.Query.clock(pose.elapsed()), variables);
        }
        context.time = pose.time();
        expressions.apply(context);
        return context;
    }

    static byte @NonNull [] bytes(@NonNull String path) throws IOException {
        try (val input = Minecraft.getInstance().getResourceManager().open(Identifier.parse(path))) {
            val data = input.readNBytes(BlockbenchProject.MAX_BYTES + 1);
            if (data.length > BlockbenchProject.MAX_BYTES) throw new IllegalArgumentException("resource exceeds 16 MiB");
            return data;
        }
    }

    private Map<String, Bone> bakeBones(com.google.gson.JsonArray entries, float width, float height,
                                        Map<String, String> hierarchy) {
        val bones = new LinkedHashMap<String, Bone>();
        for (val item : entries) {
            val json = item.getAsJsonObject();
            val name = json.get("name").getAsString();
            val bone = new Bone(name, vector(json.get("pivot"), 0), vector(json.get("rotation"), 0),
                new ArrayList<>(), new ArrayList<>(), null, null, emissive != null);
            bones.put(name, bone);
            if (json.has("parent")) hierarchy.put(name, json.get("parent").getAsString());
            if (!json.has("cubes")) continue;
            for (val cube : json.getAsJsonArray("cubes")) {
                bone.cubes.add(bake(cube.getAsJsonObject(), width, height));
            }
        }
        return bones;
    }

    private void loadArms(JsonObject json, Map<String, Bone> body) {
        Map<String, Bone> source = body;
        if (json.has("geometry")) {
            if (!body.values().stream().allMatch(b -> b.surfaces == null && b.skin == null))
                throw new IllegalArgumentException("geometry requires a single texture");
            var geo = json.getAsJsonObject("geometry");
            var desc = geo.getAsJsonObject("description");
            float width = number(desc.get("texture_width")), height = number(desc.get("texture_height"));
            if (!(width > 0 && width <= 8192 && height > 0 && height <= 8192))
                throw new IllegalArgumentException("geometry.description");
            var entries = geo.getAsJsonArray("bones");
            new BedrockModelLimits(Math.min(FirstPersonArms.MAX_BONES, LIMITS.bones()),
                Math.min(FirstPersonArms.MAX_CUBES, LIMITS.cubes())).validate(FirstPersonArms.KEY, entries);
            var hierarchy = new HashMap<String, String>();
            source = bakeBones(entries, width, height, hierarchy);
            link(source, hierarchy, new ArrayList<>());
        }
        var spec = FirstPersonArms.read(json, source.keySet(), clips.keySet());
        var right = arm(spec.right(), source, "right");
        var left = arm(spec.left(), source, "left");
        var visited = new java.util.HashSet<String>();
        int cubes = inspectArm(right.bones.get(0), visited) + inspectArm(left.bones.get(0), visited);
        if (visited.size() > FirstPersonArms.MAX_BONES || cubes > FirstPersonArms.MAX_CUBES)
            throw new IllegalArgumentException("arm geometry exceeds budget");
        rightArm = right;
        leftArm = left;
    }

    private Arm arm(FirstPersonArms.Side side, Map<String, Bone> source, String name) {
        var root = source.get(side.bone());
        if (inspectArm(root, new java.util.HashSet<>()) == 0)
            throw new IllegalArgumentException(name + ".bone has no faces");
        return new Arm(side, List.of(root), clips.get(side.clip()));
    }

    private static int inspectArm(Bone bone, Set<String> visited) {
        if (!visited.add(bone.name)) throw new IllegalArgumentException("overlapping arms");
        int cubes = 0;
        for (var mesh : bone.cubes) cubes += (mesh.length + 6 * FACE_FLOATS - 1) / (6 * FACE_FLOATS);
        for (var child : bone.children) cubes += inspectArm(child, visited);
        return cubes;
    }

    boolean hasArms() { return rightArm != null; }

    int drawArm(boolean right, Matrix4f pose, VertexConsumer out, ModelPose sample, boolean glow) {
        var arm = right ? rightArm : leftArm;
        if (arm == null) return 0;
        var matrix = MATRICES.get().clear();
        arm.side.position(matrix.set(pose), right, arm.bones.get(0).pivot);
        var inverse = orientations && !glow ? new Matrix4f(matrix).invert() : null;
        return drawBones(arm.bones, matrix, out, sample, sample, new Vector3f(), TRANSFORMS.get(),
            dynamic ? context(sample) : null, 0, glow, inverse, Map.of(), -1);
    }

    ModelPose armPose(boolean right, float elapsed, int light, int overlay, Molang.Query query) {
        var arm = right ? rightArm : leftArm;
        var clip = arm.clip;
        return new ModelPose(clip, clip == null ? 0 : clip.time(elapsed), null, Set.of(), arm.side.clip(),
            Map.of(), light, overlay, elapsed, query, null);
    }

    private void link(@NonNull Map<String, Bone> bones) {
        link(bones, parents, roots);
    }

    private static void link(Map<String, Bone> bones, Map<String, String> parents, List<Bone> roots) {
        for (val bone : bones.values()) {
            val parent = parents.get(bone.name);
            if (parent == null) roots.add(bone);
            else if (bones.containsKey(parent)) bones.get(parent).children.add(bone);
            else throw new IllegalArgumentException("Unknown parent");
            int n = 1;
            for (var p = parent; p != null; p = parents.get(p)) {
                if (++n > 64) throw new IllegalArgumentException("Cyclic or deep skeleton");
            }
        }
    }

    private void locator(@NonNull Map<String, Bone> bones, @NonNull String joint, @NonNull String id,
                         @NonNull Vector3f offset, @NonNull Vector3f rotation) {
        if (locators.put(id, new Locator(chain(bones, joint), offset, rotation.mul(RAD))) != null || locators.size() > 512) {
            throw new IllegalArgumentException("Duplicate or excessive locators");
        }
    }

    private void warn(@NonNull String resource, @NonNull String path) {
        if (warnings++ >= 32) return;
        org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("Model {} - animation/texture fallback: {}", resource,
            path.substring(0, Math.min(path.length(), 256)).replaceAll("[\\p{Cntrl}]", "?"));
    }

    private List<Bone> chain(Map<String, Bone> bones, String joint) {
        val chain = new ArrayList<Bone>();
        for (var name = joint; name != null; name = parents.get(name)) {
            if (!bones.containsKey(name) || chain.size() >= 64) throw new IllegalArgumentException("Invalid locator chain");
            chain.add(0, bones.get(name));
        }
        return List.copyOf(chain);
    }

    private boolean anchor(Map<String, Bone> bones, Map<String, Locator> nativePoints, PlayerRig.Anchor spec) {
        if (locators.size() >= 512 || locators.containsKey(spec.id())) return false;
        if (spec.bone() != null) {
            val joint = bones.get(spec.bone());
            if (joint == null) return false;
            locators.put(spec.id(), new Locator(chain(bones, joint.name), new Vector3f(joint.pivot).add(spec.offset()),
                spec.rotation() == null ? new Vector3f() : spec.rotation()));
        } else {
            val point = nativePoints.get(spec.locator());
            if (point == null) return false;
            locators.put(spec.id(), new Locator(point.chain, new Vector3f(point.offset).add(spec.offset()),
                spec.rotation() == null ? point.rotation : spec.rotation()));
        }
        return true;
    }

    private void animations(@NonNull NbtCompound config, Map<String, Bone> bones, YsmPlayerPack.@Nullable Source player) {
        if (player != null || config.contains("animations")) {
            val path = player == null ? config.getString("animations", "") : player.manifest();
            try {
                val source = player == null ? new String(bytes(path), java.nio.charset.StandardCharsets.UTF_8) : "";
                val file = player == null ? com.google.gson.JsonParser.parseString(source).getAsJsonObject() : player.animation();
                val data = file.has("animations") ? file.getAsJsonObject("animations") : new JsonObject();
                if ((!file.has("animations") && !file.has("clip-resources")) || data.size() > 512) throw new IllegalArgumentException("invalid animation count");
                for (val entry : data.entrySet()) {
                    val name = entry.getKey();
                    try {
                        int before = warnings;
                        val clip = AnimationClip.parse(entry.getValue().getAsJsonObject(), field -> warn(path, name + "." + field));
                        if (before == warnings || !clips.containsKey(name)) {
                            clips.put(name, clip);
                            library.remember(name, entry.getValue().getAsJsonObject());
                        }
                    } catch (RuntimeException error) {
                        warn(path, name + " (invalid animation)");
                        clips.putIfAbsent(name, new AnimationClip(.05f, false, Map.of()));
                    }
                }
                library.index(file);
                if (file.has("neigeengine:player_rig")) {
                    try {
                        val nativePoints = Map.copyOf(locators);
                        rig = PlayerRig.read(file.getAsJsonObject("neigeengine:player_rig"),
                            spec -> anchor(bones, nativePoints, spec), this::hasLocator,
                            field -> warn(path, "neigeengine:player_rig." + field));
                    } catch (RuntimeException invalid) {
                        warn(path, "neigeengine:player_rig (invalid profile)");
                    }
                }
                if (ysmGrips()) {
                    var joints = new HashMap<String, YsmBowPose.Joint>();
                    bones.forEach((k, b) -> joints.put(k, new YsmBowPose.Joint(parents.get(k), b.pivot, b.rotation)));
                    YsmBowPose.prepare(joints, clips);
                }
                if (file.has("neigeengine:player_motion")) {
                    try {
                        motion = PlayerMotion.read(file.getAsJsonObject("neigeengine:player_motion"), clips, inputs);
                        dynamic |= motion.hasScripts();
                    } catch (RuntimeException invalid) {
                        warn(path, "neigeengine:player_motion (invalid profile)");
                    }
                }
                if (file.has("neigeengine:player_controllers")) {
                    try {
                        if (motion == null || motion.version() != 2) throw new IllegalArgumentException("requires motion v2");
                        controls = ControllerParser.read(file.getAsJsonObject("neigeengine:player_controllers"),
                            clips, this::hasBone);
                    } catch (RuntimeException invalid) {
                        warn(path, "neigeengine:player_controllers (" + invalid.getMessage() + ")");
                    }
                }
                if (file.has(FirstPersonArms.KEY)) {
                    try {
                        loadArms(file.getAsJsonObject(FirstPersonArms.KEY), bones);
                    } catch (RuntimeException invalid) {
                        warn(path, FirstPersonArms.KEY + " (" + invalid.getMessage() + ")");
                    }
                }
                if (file.has(PlayerDynamics.KEY)) {
                    try {
                        dynamics = PlayerDynamics.read(source, file, names);
                    } catch (RuntimeException invalid) {
                        warn(path, PlayerDynamics.KEY + " (" + invalid.getMessage() + ")");
                    }
                }
            } catch (IOException | RuntimeException error) {
                warn(path, "animations (invalid file)");
                val selected = config.getString("clip", "");
                if (!selected.isEmpty()) clips.putIfAbsent(selected, new AnimationClip(.05f, false, Map.of()));
            }
        }
        val origin = player == null ? config.getString("geometry", "") : player.manifest();
        if (player != null && (!clips.containsKey("idle") || clips.get("idle").bones().isEmpty())) {
            throw new IllegalArgumentException(origin + ": YSM has no playable idle");
        }
        clips.replaceAll((name, clip) -> inspectClip(origin, name, clip));
    }

    private @NonNull AnimationClip referencedClip(@NonNull String name, @NonNull JsonObject data) {
        val clip = inspectClip(name, name, AnimationClip.parse(data, field -> warn(name, field)));
        // The first reference can introduce MoLang query inputs or global rotations.
        if (dynamic) bindGeometry(clipBones);
        return clip;
    }

    private @NonNull AnimationClip inspectClip(@NonNull String source, @NonNull String name, @NonNull AnimationClip clip) {
        for (val track : clip.bones().values()) {
            global |= track.rotation().global();
            for (val axis : List.of(track.rotation(), track.position(), track.scale())) {
                val keys = axis.expressions();
                if (keys == null) continue;
                dynamic = true;
                for (val key : keys) if (key != null)
                    for (val expression : key) if (expression != null) inputs.addAll(expression.inputs());
                if (axis.incoming() != null) for (val key : axis.incoming()) if (key != null && key.axes() != null)
                    for (val expression : key.axes()) if (expression != null) inputs.addAll(expression.inputs());
            }
        }
        if (!clip.cues().isEmpty()) {
            val valid = clip.cues().stream().filter(c -> c.locator().isEmpty() || hasLocator(c.locator())).toList();
            if (valid.size() != clip.cues().size()) {
                warn(source, name + ".effects.locator");
                return new AnimationClip(clip.duration(), clip.loop(), clip.bones(), valid);
            }
        }
        return clip;
    }

    boolean animated() { return animated; }
    boolean dynamic() { return dynamic; }
    int warnings() { return warnings; }
    boolean emissive() { return emissive != null && intensity > 0; }
    @NonNull net.minecraft.client.renderer.rendertype.RenderType emissionType() {
        return net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive(emissive);
    }

    public @NonNull Identifier texture() { return texture; }
    public boolean available() {
        return atlas != null || Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
    }
    @Nullable BlockbenchAtlas atlas() { return atlas; }
    boolean hasBone(@NonNull String name) { return names.contains(name); }
    @Nullable String parent(@NonNull String name) { return parents.get(name); }
    boolean hasLocator(@NonNull String name) { return locators.containsKey(name); }
    public @Nullable AnimationClip clip(@NonNull String name) {
        val clip = library.get(name);
        if (clip != null) for (val cue : clip.cues()) checkLocator(cue.locator());
        return clip;
    }

    void checkLocator(@NonNull String name) {
        if (!name.isEmpty() && !locators.containsKey(name)) throw new IllegalArgumentException("Unknown locator " + name);
    }

    @NonNull Matrix4f locator(@NonNull String name, @NonNull AnimationClip clip, float time,
                             @Nullable BoneBlend blend) {
        return locator(name, new ModelPose(clip, time, blend, Set.of(), "", Map.of(), 0, 0));
    }

    @Nullable Matrix4f locator(@NonNull String name, @NonNull ModelPose pose) {
        val point = locators.get(name);
        if (point == null) throw new IllegalArgumentException("Unknown locator " + name);
        val matrix = new Matrix4f().scale(scale);
        val transforms = TRANSFORMS.get();
        val context = dynamic ? context(pose) : null;
        int depth = 0;
        var sample = pose;
        for (val bone : point.chain) {
            if (pose.hidden().contains(bone.name)) return null;
            sample = pose.at(bone.name, sample);
            transforms.joint(matrix, bone.name, bone.pivot, bone.rotation, sample, context, depth++, global);
        }
        val r = point.rotation;
        return matrix.translate(point.offset).rotateZYX(r.z, r.y, r.x);
    }

    // Each row has four corner bit masks followed by its outward normal.
    private static final int[][] FACES = {
        {0, 4, 6, 2, -1, 0, 0}, {1, 0, 2, 3, 0, 0, -1}, {5, 1, 3, 7, 1, 0, 0},
        {4, 5, 7, 6, 0, 0, 1}, {6, 7, 3, 2, 0, 1, 0}, {0, 1, 5, 4, 0, -1, 0}
    };

    private static final @NonNull String[] FACE_NAMES = {"west", "north", "east", "south", "up", "down"};
    private static final int FACE_FLOATS = 3 + 4 * 5;

    static float @NonNull [] bake(@NonNull JsonObject json, float width, float height) {
        val origin = vector(json.get("origin"), 0);
        val size = vector(json.get("size"), 0);
        val uv = json.get("uv");
        float u = uv.isJsonArray() ? number(uv.getAsJsonArray().get(0)) : 0;
        float v = uv.isJsonArray() ? number(uv.getAsJsonArray().get(1)) : 0;
        float x = size.x, y = size.y, z = size.z;
        float inflate = json.has("inflate") ? number(json.get("inflate")) : 0;
        float[][] rects = {{u, v+z, z, y}, {u+z, v+z, x, y}, {u+z+x, v+z, z, y},
            {u+z+x+z, v+z, x, y}, {u+z, v, x, z}, {u+z+x, v, x, z}};
        val pivot = vector(json.get("pivot"), 0);
        val rotation = vector(json.get("rotation"), 0);
        val matrix = new Matrix4f().translate(pivot).rotateZYX(rotation.z*RAD, rotation.y*RAD, rotation.x*RAD)
            .translate(-pivot.x, -pivot.y, -pivot.z);
        val result = new float[6 * FACE_FLOATS];
        int index = 0;
        for (int face = 0; face < 6; face++) {
            val rect = rects[face];
            if (!uv.isJsonArray()) {
                val def = uv.getAsJsonObject().getAsJsonObject(FACE_NAMES[face]);
                if (def == null) continue;
                val originUv = def.getAsJsonArray("uv");
                rect[0] = number(originUv.get(0));
                rect[1] = number(originUv.get(1));
                val extent = def.getAsJsonArray("uv_size");
                if (extent != null) {
                    rect[2] = number(extent.get(0));
                    rect[3] = number(extent.get(1));
                }
            }
            val f = FACES[face];
            val normal = matrix.transformDirection(new Vector3f(f[4], f[5], f[6]));
            result[index++] = normal.x;
            result[index++] = normal.y;
            result[index++] = normal.z;
            for (int j = 0; j < 4; j++) {
                int mask = f[j];
                val point = matrix.transformPosition(new Vector3f(
                    origin.x + ((mask & 1) != 0 ? x + inflate : -inflate),
                    origin.y + ((mask & 2) != 0 ? y + inflate : -inflate),
                    origin.z + ((mask & 4) != 0 ? z + inflate : -inflate)));
                result[index++] = point.x;
                result[index++] = point.y;
                result[index++] = point.z;
                result[index++] = (rect[0] + (j == 1 || j == 2 ? rect[2] : 0)) / width;
                result[index++] = (rect[1] + (j < 2 ? rect[3] : 0)) / height;
            }
        }
        if (index == 0) throw new IllegalArgumentException("No textured cube faces");
        return index == result.length ? result : java.util.Arrays.copyOf(result, index);
    }

    public int draw(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time, @Nullable AnimationClip clip,
                    @NonNull org.joml.Quaternionfc orientation) {
        return drawBlended(pose, out, time, clip, null);
    }

    int drawBlended(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time,
                    @Nullable AnimationClip clip, @Nullable BoneBlend blend) {
        return drawModel(pose, out, new ModelPose(clip, time, blend, Set.of(), "", Map.of(),
            0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY));
    }

    int drawModel(@NonNull Matrix4f pose, @NonNull VertexConsumer out, @NonNull ModelPose sample) {
        return drawModel(pose, out, sample, false);
    }

    int drawWorld(@NonNull Matrix4f pose, @NonNull VertexConsumer out, @NonNull ModelPose sample, boolean glow) {
        // Bedrock's two layers share UVs. Blockbench's emissive pass already has the animated atlas UVs.
        if (bloom == null || glow != emissive()) return drawModel(pose, out, sample, glow);
        val sink = EntityGlow.captureModel(texture, bloomMask, glow ? emissive : null, pose, out,
            intensity, bloom, bloomVertices);
        return drawModel(pose, sink, sample, glow, Map.of());
    }

    int drawModel(@NonNull Matrix4f pose, @NonNull VertexConsumer out, @NonNull ModelPose sample, boolean glow) {
        val sink = glow && emissive != null
            ? EntityGlow.capture(emissive, pose, out, intensity) : out;
        return drawModel(pose, sink, sample, glow, Map.of());
    }

    int drawModel(@NonNull Matrix4f pose, @NonNull VertexConsumer out, @NonNull ModelPose sample, boolean glow,
                  @NonNull Map<String, Integer> dyes) {
        val matrix = MATRICES.get().clear();
        matrix.set(pose).scale(scale);
        val inverse = orientations && !glow ? new Matrix4f(matrix).invert() : null;
        return drawBones(roots, matrix, out, sample, sample, new Vector3f(), TRANSFORMS.get(),
            dynamic ? context(sample) : null, 0, glow, inverse, dyes, -1);
    }

    private static void captureBone(Molang.@NonNull Context context, @NonNull String name, @NonNull Matrix4f transform) {
        if (!transform.isFinite()) return;
        val scale = transform.getScale(new Vector3f());
        val rotation = transform.getUnnormalizedRotation(new org.joml.Quaternionf()).getEulerAnglesZYX(new Vector3f()).div(RAD);
        if (!rotation.isFinite()) rotation.zero();
        val trs = Map.of("t", xyz(transform.getTranslation(new Vector3f())), "r", xyz(rotation), "s", xyz(scale));
        val matrix = new ArrayList<Float>(16);
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) matrix.add(transform.get(i, j));
        context.recordBone(name, Map.of("q.bone_orientation_trs", trs, "q.bone_orientation_matrix", matrix));
    }

    private int drawBones(@NonNull List<Bone> bones, @NonNull Matrix4fStack matrix,
                                 @NonNull VertexConsumer out, @NonNull ModelPose pose,
                                 @NonNull ModelPose inherited, @NonNull Vector3f scratch, @NonNull ModelTransforms transforms,
                                 Molang.@Nullable Context context, int depth, boolean glow, @Nullable Matrix4f inverse,
                                 @NonNull Map<String, Integer> dyes, int inheritedColor) {
        int count = 0;
        int tick = (int) (pose.elapsed() * 20);
        for (val bone : bones) {
            if (pose.hidden().contains(bone.name)) continue;
            val sample = pose.at(bone.name, inherited);
            if (sample.clip() != null && !sample.clip().visible(bone.name, sample.time())) continue;
            matrix.pushMatrix();
            transforms.joint(matrix, bone.name, bone.pivot, bone.rotation, sample, context, depth, global);
            if (inverse != null && context != null && context.needsBone(bone.name))
                captureBone(context, bone.name, inverse.mul(matrix, new Matrix4f()));
            int color = dyes.isEmpty() ? -1 : dyes.getOrDefault(bone.name, inheritedColor);
            if (glow && intensity < 1) color = (Math.round(255 * intensity) << 24) | (color & 0xFFFFFF);
            for (val base : bone.cubes) {
                if (glow && !bone.glow) continue;
                val mesh = bone.skin == null ? base : transforms.skin(bone.skin, base, pose, sample, context, depth + 1);
                for (int i = 0; i < base.length;) {
                    val surface = bone.surfaces == null ? null : bone.surfaces[i / FACE_FLOATS];
                    if (glow && atlas != null && (surface == null || !surface.glow())) { i += FACE_FLOATS; continue; }
                    float u = glow && surface != null ? surface.glowU() : 0;
                    float v = surface == null ? 0 : surface.offset(tick, glow);
                    scratch.set(mesh[i++], mesh[i++], mesh[i++]);
                    matrix.transformDirection(scratch);
                    if (scratch.lengthSquared() > 0) scratch.normalize();
                    for (int j = 0; j < 4; j++) {
                        pers.neige.engine.client.effect.Vertices.texture(out, matrix, mesh[i++], mesh[i++], mesh[i++],
                            mesh[i++] + u, mesh[i++] + v, color, sample.overlay(), glow ? 0xF000F0 : sample.light(),
                            scratch.x, scratch.y, scratch.z);
                    }
                    count += 4;
                }
            }
            if (!bone.children.isEmpty()) count += drawBones(bone.children, matrix, out, pose, sample, scratch,
                transforms, context, depth + 1, glow, inverse, dyes, color);
            matrix.popMatrix();
        }
        return count;
    }
}
