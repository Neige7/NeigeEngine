package pers.neige.engine.client.effect.navigation;

import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.VertexConsumer;
import pers.neige.engine.client.effect.Vertices;
import java.io.IOException;
import java.util.List;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import pers.neige.engine.client.effect.world.BedrockModel;
import pers.neige.engine.client.effect.world.WorldEffects;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.common.nbt.NbtCompound;

/** One static pointer per navigation. It never claims an effect slot or plays model cues. */
@RequiredArgsConstructor
final class NavigationArrow {
    private final @NonNull String id;
    private final @Nullable BedrockModel model;
    private final @NonNull Shape shape;
    private static final @NonNull NavigationArrow BUILTIN = new NavigationArrow("builtin", null,
        new Shape(new Vector3f(0, 0, -.5f), new Vector3f(0, 0, .5f), new Matrix4f()));

    static @NonNull NavigationArrow load(@Nullable String id, @NonNull WorldEffects world, @NonNull NbtCompound presets) {
        if (id == null) return BUILTIN;
        val preset = presets.getCompound(id);
        if (preset == null || !"model".equals(preset.getString("type", ""))) return BUILTIN;
        try {
            if (!(world.resolve(id, preset) instanceof BedrockModel model)
                || Minecraft.getInstance().getResourceManager().getResource(model.texture()).isEmpty()) return BUILTIN;
            // Probe the actual bind pose once, including parent rotations, pivots and model scale.
            val shape = ModelProbe.measure(model);
            if (shape != null) return new NavigationArrow(id, model, shape);
        } catch (IOException | RuntimeException ignored) {
            // Missing or malformed resource packs should not interrupt guidance.
        }
        return BUILTIN;
    }

    static @NonNull List<Cell> remaining(@NonNull List<Cell> path, @NonNull Cell start, @NonNull Cell goal) {
        if (path.isEmpty() || !path.get(path.size() - 1).equals(goal)) return List.of();
        int index = path.indexOf(start);
        if (index < 0) return List.of();
        return index == 0 ? path : path.subList(index, path.size());
    }

    static @Nullable Cell turn(@NonNull List<Cell> path) {
        for (int i = 1; i + 1 < path.size(); i++) {
            val from = path.get(i - 1);
            val here = path.get(i);
            val to = path.get(i + 1);
            if (here.x() - from.x() != to.x() - here.x() || here.z() - from.z() != to.z() - here.z()) return here;
        }
        return null;
    }

    @Nullable Frame extract(@NonNull ExtractLevelRenderStateEvent event, @NonNull Vec3 goal, @Nullable Vec3 turn) {
        val camera = event.getCamera();
        val mc = Minecraft.getInstance();
        val player = mc.player;
        if (player == null || camera.entity() != player) return null;
        val feet = player.getPosition(camera.getCameraEntityPartialTicks(event.getDeltaTracker()));
        val target = turn == null || feet.distanceToSqr(turn) < 1.0E-8 ? goal : turn;
        if (feet.distanceToSqr(target) < 1.0E-8) return null;
        val eye = camera.position();
        boolean first = !camera.isDetached();
        val pose = placement(first, camera.getFov(), camera.forwardVector(), camera.upVector(),
            feet.x - eye.x, feet.y - eye.y, feet.z - eye.z, target.x - feet.x, target.y - feet.y, target.z - feet.z);
        return new Frame(this, pose.mul(shape.fit), eye, target, first);
    }

    // At 55 degrees even the nearest point (.65 blocks) has more than .32 blocks of vertical clearance.
    static float viewScale(float degrees) {
        return degrees > 0 && degrees < 55 ? degrees / 55 : 1;
    }

    // Camera-relative translation preserves precision near the world border. The local nose is +Z.
    static @NonNull Matrix4f placement(boolean first, float fov, @NonNull Vector3fc forward, @NonNull Vector3fc up,
                                       double x, double y, double z, double dx, double dy, double dz) {
        val pose = new Matrix4f();
        float scale = first ? viewScale(fov) : 1;
        if (first) {
            float drop = .22f * scale;
            pose.translation(.75f * forward.x() - drop * up.x(), .75f * forward.y() - drop * up.y(),
                .75f * forward.z() - drop * up.z());
        } else pose.translation((float) x, (float) (y + 2.25), (float) z);
        return pose.rotateY((float) Math.atan2(dx, dz)).rotateX((float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)))
            .scale(first ? .2f * scale : .8f);
    }

    record Frame(@NonNull NavigationArrow arrow, @NonNull Matrix4fc transform, @NonNull Vec3 eye,
                 @NonNull Vec3 target, boolean first) {
        @NonNull String modelId() { return arrow.id; }

        @NonNull RenderType type() {
            return arrow.model == null ? RenderTypes.debugQuads() : arrow.model.renderType();
        }

        int draw(@NonNull Matrix4fc pose, @NonNull VertexConsumer out, @NonNull Quaternionfc orientation) {
            val matrix = new Matrix4f(pose).mul(transform);
            if (arrow.model != null) return arrow.model.draw(matrix, out, 0, null, orientation);
            int count = 0;
            for (val face : FACES) {
                for (int i = 1; i <= 4; i++) {
                    val p = POINTS[face[i]];
                    Vertices.color(out, matrix, p.x(), p.y(), p.z(), face[0]);
                    count++;
                }
            }
            return count;
        }

        @NonNull JsonArray endpoint(boolean tip) {
            val point = transform.transformPosition(tip ? arrow.shape.tip : arrow.shape.tail, new Vector3f());
            val xyz = new JsonArray(3);
            xyz.add(eye.x + point.x);
            xyz.add(eye.y + point.y);
            xyz.add(eye.z + point.z);
            return xyz;
        }
    }

    // Rear cap, narrow stem, swept shoulders and a broad diamond head.
    private static final Vector3fc[] POINTS = {
        BUILTIN.shape.tail, BUILTIN.shape.tip,
        new Vector3f(-.08f, 0, -.43f), new Vector3f(0, .07f, -.43f),
        new Vector3f(.08f, 0, -.43f), new Vector3f(0, -.07f, -.43f),
        new Vector3f(-.08f, 0, -.02f), new Vector3f(0, .07f, -.02f),
        new Vector3f(.08f, 0, -.02f), new Vector3f(0, -.07f, -.02f),
        new Vector3f(-.30f, 0, -.12f), new Vector3f(0, .17f, -.12f),
        new Vector3f(.30f, 0, -.12f), new Vector3f(0, -.17f, -.12f)
    };
    private static final int[][] FACES = {
        {0xFFE97722, 0, 2, 3, 0}, {0xFFFD9824, 0, 3, 4, 0}, {0xFFD75019, 0, 4, 5, 0}, {0xFFC24115, 0, 5, 2, 0},
        {0xFFFFC24C, 2, 6, 7, 3}, {0xFFFFE288, 3, 7, 8, 4}, {0xFFFF962A, 4, 8, 9, 5}, {0xFFE26D21, 5, 9, 6, 2},
        {0xFFD75019, 6, 10, 11, 7}, {0xFFE97722, 7, 11, 12, 8}, {0xFFC24115, 8, 12, 13, 9}, {0xFFB93B14, 9, 13, 10, 6},
        {0xFFFFCE5A, 10, 1, 1, 11}, {0xFFFFEEA3, 11, 1, 1, 12}, {0xFFFFA323, 12, 1, 1, 13}, {0xFFF78020, 13, 1, 1, 10}
    };

    record Shape(@NonNull Vector3fc tail, @NonNull Vector3fc tip, @NonNull Matrix4fc fit) {}

    /** The two support faces perpendicular to local Z define the actual model's pointing axis. */
    static class Bounds {
        private final @NonNull Vector3f point = new Vector3f();
        private final @NonNull Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        private final @NonNull Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        private final @NonNull Vector3f tailMin = new Vector3f(), tailMax = new Vector3f();
        private final @NonNull Vector3f tipMin = new Vector3f(), tipMax = new Vector3f();

        void include(float x, float y, float z) {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) throw new IllegalArgumentException("Model vertex");
            if (z < min.z) tailMin.set(tailMax.set(x, y, z));
            if (z > max.z) tipMin.set(tipMax.set(x, y, z));
            point.set(x, y, z);
            if (z == min.z) {
                tailMin.min(point);
                tailMax.max(point);
            }
            if (z == max.z) {
                tipMin.min(point);
                tipMax.max(point);
            }
            min.min(point);
            max.max(point);
        }

        @Nullable Shape shape() {
            val size = new Vector3f(max).sub(min);
            float extent = Math.max(size.x, Math.max(size.y, size.z));
            if (!(size.z > 1.0E-6f) || !Float.isFinite(extent)) return null;
            val tip = new Vector3f(tipMin).lerp(tipMax, .5f);
            val tail = new Vector3f(tailMin).lerp(tailMax, .5f);
            val center = new Vector3f(tip).lerp(tail, .5f);
            val axis = new Vector3f(tip).sub(tail).div(extent);
            val fit = new Matrix4f().scale(1 / extent).rotateTowards(axis, new Vector3f(0, 1, 0))
                .transpose3x3().translate(-center.x, -center.y, -center.z);
            return fit.isFinite() ? new Shape(tail, tip, fit) : null;
        }
    }

}
