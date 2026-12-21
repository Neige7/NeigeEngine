package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import static pers.neige.engine.client.effect.AnimationClip.number;

/** Work in emitter space. All particles in one draw share the same eye vector. */
final class ParticleFacing {
    private final String mode;
    private final float threshold;
    final boolean directional;
    final ParticleMath.@Nullable Vector custom;

    ParticleFacing(@NonNull JsonObject node) {
        mode = node.has("facing_camera_mode") ? node.get("facing_camera_mode").getAsString() : "rotate_xyz";
        directional = mode.equals("lookat_direction");
        val spec = directional ? node.getAsJsonObject("direction") : null;
        threshold = spec != null && spec.has("min_speed_threshold") ? number(spec.get("min_speed_threshold")) : 0.01f;
        if (threshold < 0) throw new IllegalArgumentException("Negative direction threshold");
        val source = spec != null && spec.has("mode") ? spec.get("mode").getAsString() : "derive_from_velocity";
        custom = switch (source) {
            case "derive_from_velocity" -> null;
            case "custom" -> {
                if (!spec.has("custom_direction")) throw new IllegalArgumentException("Missing custom direction");
                yield ParticleMath.Vector.read(spec.get("custom_direction"));
            }
            default -> throw new IllegalArgumentException("Unknown particle direction mode");
        };
    }

    @Nullable Vector3f eye(@NonNull Matrix4f pose, @NonNull Quaternionfc view) {
        if (mode.equals("rotate_y")) return view.transform(new Vector3f(0, 0, 1));
        if (!mode.equals("lookat_xyz") && !mode.equals("lookat_y") && !directional) return null;
        return new Matrix4f(pose).invertAffine().getTranslation(new Vector3f());
    }

    void orient(@NonNull Matrix4f output, @Nullable Vector3f eye, @NonNull Quaternionfc view,
                float x, float y, float z, float dx, float dy, float dz) {
        if (eye == null) {
            output.rotate(view);
            return;
        }
        boolean rotate = mode.equals("rotate_y");
        float nx = rotate ? eye.x : eye.x - x;
        float ny = rotate || mode.equals("lookat_y") ? 0 : eye.y - y;
        float nz = rotate ? eye.z : eye.z - z;
        float length = nx*nx + ny*ny + nz*nz;
        if (!Float.isFinite(length) || length < 1e-12f) {
            output.rotate(view);
            return;
        }
        if (directional && dx*dx + dy*dy + dz*dz >= threshold*threshold) {
            // Project the particle tangent onto the camera-facing plane. The long (U) axis follows it.
            float ux = ny*dz - nz*dy, uy = nz*dx - nx*dz, uz = nx*dy - ny*dx;
            float up = ux*ux + uy*uy + uz*uz;
            if (Float.isFinite(up) && up > 1e-10f * length) {
                output.rotateTowards(nx, ny, nz, ux, uy, uz);
                return;
            }
        }
        if (nx*nx + nz*nz > 1e-10f * length) output.rotateTowards(nx, ny, nz, 0, 1, 0);
        else output.rotateTowards(nx, ny, nz, 0, 0, ny > 0 ? -1 : 1);
    }
}
