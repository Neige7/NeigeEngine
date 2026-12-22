package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static pers.neige.engine.client.effect.AnimationClip.number;
import static pers.neige.engine.client.effect.AnimationClip.vector;

/** Bind in armature space. Face corners sharing a mesh vertex also share its deformation. */
public final class Skin {
    public record Bone(@NonNull String name, int parent, @NonNull Vector3f origin, @NonNull Vector3f rotation,
                       @NonNull Matrix4f inverse) {}
    private record Vertex(@NonNull Vector3f point, int @NonNull [] bones, float @NonNull [] weights) {}
    public final @NonNull List<Bone> bones = new ArrayList<>();
    private final @NonNull List<Vertex> vertices = new ArrayList<>();
    private final @NonNull List<JsonObject> weights = new ArrayList<>();
    private final @NonNull Map<Vector3f, Integer> indices = new java.util.IdentityHashMap<>();
    private int @NonNull [] corners = new int[64];
    private int end;

    int add(@NonNull String name, @NonNull JsonObject definition, int parent) {
        val origin = vector(definition.get("origin"), 0);
        val angles = vector(definition.get("rotation"), 0);
        val bind = new Matrix4f();
        if (parent >= 0) bind.set(bones.get(parent).inverse).invert();
        float rad = (float) (Math.PI / 180);
        bind.translate(origin).rotateZYX(angles.z * rad, angles.y * rad, angles.x * rad).invert();
        if (!bind.isFinite()) throw new IllegalArgumentException("invalid armature bind");
        bones.add(new Bone(name, parent, origin, angles, bind));
        weights.add(definition.getAsJsonObject("vertex_weights"));
        return bones.size() - 1;
    }

    void bind(@NonNull String mesh, @NonNull String id, @NonNull Vector3f point, int offset) {
        Integer index = indices.get(point);
        if (index == null) {
            val key = mesh.substring(0, Math.min(6, mesh.length())) + ":" + id;
            val ids = new int[4];
            val amounts = new float[4];
            for (int i = 0; i < weights.size(); i++) {
                val entries = weights.get(i);
                if (entries == null) continue;
                val value = entries.has(key) ? entries.get(key) : entries.get(id);
                if (value == null) continue;
                float amount = number(value);
                if (amount < 0) throw new IllegalArgumentException("negative vertex weight");
                if (amount <= amounts[3]) continue;
                int slot = 3;
                while (slot > 0 && amount > amounts[slot - 1]) {
                    amounts[slot] = amounts[slot - 1];
                    ids[slot] = ids[slot - 1];
                    slot--;
                }
                amounts[slot] = amount;
                ids[slot] = i;
            }
            double sum = (double) amounts[0] + amounts[1] + amounts[2] + amounts[3];
            index = -1;
            if (sum > 0) {
                for (int i = 0; i < 4; i++) amounts[i] /= sum;
                index = vertices.size();
                vertices.add(new Vertex(point, ids, amounts));
            }
            indices.put(point, index);
        }
        if (index < 0) return;
        if (end == corners.length) corners = Arrays.copyOf(corners, end * 2);
        corners[end++] = offset;
        corners[end++] = index;
    }

    boolean finish() {
        indices.clear();
        weights.clear();
        corners = Arrays.copyOf(corners, end);
        return end > 0;
    }

    /** Scratch lifetime is one thread, never an entity, model, PNG or resource generation. */
    public static final class Buffer {
        private float @NonNull [] xyz = new float[0], mesh = new float[0];
        private final @NonNull Vector3f point = new Vector3f(), edge = new Vector3f();
    }

    public float @NonNull [] deform(float @NonNull [] faces, Matrix4f @NonNull [] palette, @NonNull Buffer buffer) {
        if (buffer.xyz.length < 3 * vertices.size()) buffer.xyz = new float[3 * vertices.size()];
        if (buffer.mesh.length < faces.length) buffer.mesh = new float[faces.length];
        val xyz = buffer.xyz;
        val mesh = buffer.mesh;
        val point = buffer.point;
        val edge = buffer.edge;
        System.arraycopy(faces, 0, mesh, 0, faces.length);
        for (int i = 0; i < vertices.size(); i++) {
            val vertex = vertices.get(i);
            point.zero();
            for (int k = 0; k < 4 && vertex.weights[k] != 0; k++) {
                palette[vertex.bones[k]].transformPosition(vertex.point, edge);
                point.fma(vertex.weights[k], edge);
            }
            xyz[i * 3] = point.x;
            xyz[i * 3 + 1] = point.y;
            xyz[i * 3 + 2] = point.z;
        }
        for (int i = 0; i < end; i += 2) {
            int pos = corners[i], v = corners[i + 1] * 3;
            mesh[pos] = xyz[v];
            mesh[pos + 1] = xyz[v + 1];
            mesh[pos + 2] = xyz[v + 2];
        }
        for (int i = 0; i < faces.length; i += 23) {
            int a = i + 3, b = a + 5, c = b + 5;
            point.set(mesh[b] - mesh[a], mesh[b + 1] - mesh[a + 1], mesh[b + 2] - mesh[a + 2]);
            edge.set(mesh[c] - mesh[a], mesh[c + 1] - mesh[a + 1], mesh[c + 2] - mesh[a + 2]);
            point.cross(edge);
            if (point.lengthSquared() < 1e-16f) continue;
            point.normalize();
            mesh[i] = point.x;
            mesh[i + 1] = point.y;
            mesh[i + 2] = point.z;
        }
        return mesh;
    }
}
