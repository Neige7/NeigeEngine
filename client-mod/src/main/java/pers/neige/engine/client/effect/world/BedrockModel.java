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
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.client.effect.world.blockbench.BlockbenchProject;
import pers.neige.engine.common.nbt.NbtCompound;

import static pers.neige.engine.client.effect.AnimationClip.number;
import static pers.neige.engine.client.effect.AnimationClip.vector;

/** Shared skeleton and quad renderer. Both formats bake coordinates once in model pixels. */
public final class BedrockModel implements EffectAsset {
    private static final @NonNull BedrockModelLimits LIMITS = BedrockModelLimits.read(System.getProperties());
    private static final float RAD = (float) (Math.PI / 180);
    private record Bone(@NonNull String name, @NonNull Vector3f pivot, @NonNull Vector3f rotation,
                        @NonNull List<float[]> cubes, @NonNull List<Bone> children) {}
    private record Locator(@NonNull List<Bone> chain, @NonNull Vector3f offset, @NonNull Vector3f rotation) {}

    private final @NonNull List<Bone> roots = new ArrayList<>();
    private final @NonNull Map<String, AnimationClip> clips = new HashMap<>();
    private final @NonNull Map<String, Locator> locators = new HashMap<>();
    private final @NonNull Set<String> names;
    private final @NonNull Map<String, String> parents = new HashMap<>();
    private final @NonNull Identifier texture;
    private final @Nullable BlockbenchAtlas atlas;
    private final float scale;
    private static final @NonNull ThreadLocal<Matrix4fStack> MATRICES = ThreadLocal.withInitial(() -> new Matrix4fStack(65));

    BedrockModel(@NonNull NbtCompound config) throws IOException {
        scale = (float) Math.clamp(config.getDouble("scale", 1), 0.001, 64) / 16;
        val resource = config.getString("geometry", "");
        if (resource.endsWith(".bbmodel")) {
            try {
                val project = new BlockbenchProject(bytes(resource), resource, config.getString("texture", ""),
                    BedrockModel::bytes, LIMITS.bones(), LIMITS.cubes());
                val bones = new LinkedHashMap<String, Bone>();
                for (val joint : project.joints) {
                    bones.put(joint.name(), new Bone(joint.name(), joint.pivot(), joint.rotation(),
                        joint.faces().length == 0 ? List.of() : List.of(joint.faces()), new ArrayList<>()));
                    if (joint.parent() != null) parents.put(joint.name(), joint.parent());
                }
                names = Set.copyOf(bones.keySet());
                link(bones);
                project.markers.forEach((id, point) -> locator(bones, point.joint(), id, point.position(), point.rotation()));
                clips.putAll(project.clips);
                animations(config);
                atlas = new BlockbenchAtlas(project.sheet);
                texture = atlas.id;
            } catch (IOException | RuntimeException error) {
                val reason = error.getClass() == IllegalArgumentException.class ? error.getMessage() : error.getClass().getSimpleName();
                org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("Blockbench model {} - {}", resource, reason);
                throw new IllegalArgumentException("Cannot load Blockbench model " + resource, error);
            }
            return;
        }
        atlas = null;
        texture = Identifier.parse(config.getString("texture", ""));
        val geometry = EffectAsset.read(resource).getAsJsonArray("minecraft:geometry")
            .get(0).getAsJsonObject();
        val desc = geometry.getAsJsonObject("description");
        float width = number(desc.get("texture_width")), height = number(desc.get("texture_height"));
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Texture size");
        val entries = geometry.getAsJsonArray("bones");
        names = LIMITS.validate(resource, entries);
        val bones = new LinkedHashMap<String, Bone>();
        for (val item : entries) {
            val json = item.getAsJsonObject();
            val name = json.get("name").getAsString();
            val bone = new Bone(name, vector(json.get("pivot"), 0), vector(json.get("rotation"), 0),
                new ArrayList<>(), new ArrayList<>());
            bones.put(name, bone);
            if (json.has("parent")) parents.put(name, json.get("parent").getAsString());
            if (!json.has("cubes")) continue;
            for (val cube : json.getAsJsonArray("cubes")) {
                bone.cubes.add(bake(cube.getAsJsonObject(), width, height));
            }
        }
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
        animations(config);
    }

    private static byte @NonNull [] bytes(@NonNull String path) throws IOException {
        try (val input = Minecraft.getInstance().getResourceManager().open(Identifier.parse(path))) {
            val data = input.readNBytes(BlockbenchProject.MAX_BYTES + 1);
            if (data.length > BlockbenchProject.MAX_BYTES) throw new IllegalArgumentException("resource exceeds 16 MiB");
            return data;
        }
    }

    private void link(@NonNull Map<String, Bone> bones) {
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
        val chain = new ArrayList<Bone>();
        for (var name = joint; name != null; name = parents.get(name)) chain.add(0, bones.get(name));
        if (locators.put(id, new Locator(chain, offset, rotation.mul(RAD))) != null || locators.size() > 512) {
            throw new IllegalArgumentException("Duplicate or excessive locators");
        }
    }

    private void animations(@NonNull NbtCompound config) throws IOException {
        if (config.contains("animations")) {
            val animations = EffectAsset.read(config.getString("animations", "")).getAsJsonObject("animations");
            animations.entrySet().forEach(e -> clips.put(e.getKey(), AnimationClip.parse(e.getValue().getAsJsonObject())));
        }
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
        val clip = clips.get(name);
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
        val scratch = new Vector3f();
        var sample = pose;
        for (val bone : point.chain) {
            if (pose.hidden().contains(bone.name)) return null;
            sample = pose.at(bone.name, sample);
            transform(matrix, bone, sample.time(), sample.clip(), sample.blend(), scratch);
        }
        val r = point.rotation;
        return matrix.translate(point.offset).rotateZYX(r.z, r.y, r.x);
    }

    private static void transform(@NonNull Matrix4f matrix, @NonNull Bone bone, float time,
                                  @Nullable AnimationClip clip, @Nullable BoneBlend blend, @NonNull Vector3f scratch) {
        val channels = clip == null ? null : clip.bones().get(bone.name);
        val source = blend == null ? null : blend.source(bone.name);
        if (channels != null || source != null) {
            if (channels == null) scratch.zero();
            else channels.position().sample(time, scratch);
            if (source != null) source.position().lerp(scratch, blend.weight(), scratch);
            matrix.translate(scratch);
            if (channels == null) scratch.zero();
            else channels.rotation().sample(time, scratch);
            if (source != null) blend.rotate(source.rotation(), scratch);
        } else scratch.zero();
        scratch.add(bone.rotation).mul(RAD);
        val p = bone.pivot;
        matrix.translate(p).rotateZYX(scratch.z, scratch.y, scratch.x);
        if (channels != null || source != null) {
            if (channels == null) scratch.set(1);
            else channels.scale().sample(time, scratch);
            if (source != null) source.scale().lerp(scratch, blend.weight(), scratch);
            matrix.scale(scratch);
        }
        matrix.translate(-p.x, -p.y, -p.z);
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
        val matrix = MATRICES.get().clear();
        matrix.set(pose).scale(scale);
        return drawBones(roots, matrix, out, sample, sample, new Vector3f());
    }

    private static int drawBones(@NonNull List<Bone> bones, @NonNull Matrix4fStack matrix,
                                 @NonNull VertexConsumer out, @NonNull ModelPose pose,
                                 @NonNull ModelPose inherited, @NonNull Vector3f scratch) {
        int count = 0;
        for (val bone : bones) {
            if (pose.hidden().contains(bone.name)) continue;
            val sample = pose.at(bone.name, inherited);
            matrix.pushMatrix();
            transform(matrix, bone, sample.time(), sample.clip(), sample.blend(), scratch);
            for (val mesh : bone.cubes) {
                for (int i = 0; i < mesh.length;) {
                    scratch.set(mesh[i++], mesh[i++], mesh[i++]);
                    matrix.transformDirection(scratch);
                    if (scratch.lengthSquared() > 0) scratch.normalize();
                    for (int j = 0; j < 4; j++) {
                        pers.neige.engine.client.effect.Vertices.texture(out, matrix, mesh[i++], mesh[i++], mesh[i++],
                    mesh[i++], mesh[i++], -1, sample.overlay(), sample.light(), scratch.x, scratch.y, scratch.z);
                    }
                }
                count += mesh.length / FACE_FLOATS * 4;
            }
            if (!bone.children.isEmpty()) count += drawBones(bone.children, matrix, out, pose, sample, scratch);
            matrix.popMatrix();
        }
        return count;
    }
}
