package pers.neige.engine.client.effect.camera;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Camera;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.client.event.ViewportEvent;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.CameraCommand;

final class CameraTrack {
    private final @Nullable CameraPath path;
    private final float fov, yaw, pitch, roll, shake, distance;
    private final int fade, duration;
    final @Nullable CameraCommand.Focus focus;
    private final double strength, offsetY;
    int age;
    int focusSamples;
    double targetX, targetY, targetZ;
    float lastFov, lastRoll;
    int fovSamples, angleSamples;

    CameraTrack(@NonNull NbtCompound data, @Nullable CameraCommand.Focus focus) {
        duration = Math.clamp(data.getInt("duration-ticks", 60), 1, 72000);
        path = data.contains("path") ? new CameraPath(data, duration) : null;
        this.focus = focus;
        strength = data.getDouble("focus-strength", 1);
        offsetY = data.getDouble("focus-offset-y", 0);
        if (focus != null && !(strength >= 0 && strength <= 1 && Math.abs(offsetY) <= 128)) {
            throw new IllegalArgumentException("Camera focus");
        }
        fade = Math.clamp(data.getInt("fade-ticks", path == null ? 4 : 0), 0, duration / 2);
        fov = (float) Math.clamp(data.getDouble("fov-scale", 1), 0.1, 2);
        yaw = (float) data.getDouble("yaw", 0);
        pitch = (float) data.getDouble("pitch", 0);
        roll = (float) data.getDouble("roll", 0);
        shake = (float) Math.clamp(data.getDouble("shake", 0), 0, 30);
        distance = (float) Math.clamp(data.getDouble("distance", 0), 0, 32);
    }

    boolean tick() { return ++age >= duration; }

    @Nullable CameraPath.Pose pose(@NonNull Camera camera, float delta) {
        if (camera.entity() == null) return null;
        double t = age + delta;
        val base = path == null ? null : pathPose(camera, delta, t);
        if (focus == null) return base;
        if (focus.entity() != null) {
            val entity = pers.neige.engine.client.platform.ClientAccess.entity(camera.entity().level(), focus.entity());
            if (entity == null || !entity.isAlive()) return null;
            val target = entity.getEyePosition(delta);
            targetX = target.x;
            targetY = target.y + offsetY;
            targetZ = target.z;
        } else {
            targetX = focus.x();
            targetY = focus.y() + offsetY;
            targetZ = focus.z();
        }
        val pos = camera.position();
        val source = base != null ? base : new CameraPath.Pose(pos.x, pos.y, pos.z,
            camera.yRot(), camera.xRot(), camera.getRoll(), 1);
        focusSamples++;
        return source.lookAt(targetX, targetY, targetZ, weight(t) * strength);
    }

    private @NonNull CameraPath.Pose pathPose(@NonNull Camera camera, float delta, double t) {
        val point = path.sample(t);
        val eye = camera.entity().getEyePosition(delta);
        var dest = new Vec3(point.x(), point.y(), point.z());
        if (path.relative) dest = eye.add(dest);
        if (path.collision) {
            val hit = camera.entity().level().clip(new ClipContext(eye, dest, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, camera.entity()));
            if (hit.getType() != HitResult.Type.MISS) dest = hit.getLocation().lerp(eye, 0.05);
        }
        val pos = camera.position().lerp(dest, weight(t));
        val result = new CameraPath.Pose(pos.x, pos.y, pos.z, camera.yRot(), camera.xRot(), camera.getRoll(), 1)
            .interpolate(new CameraPath.Pose(pos.x, pos.y, pos.z,
                point.yaw() + (path.relative ? camera.yRot() : 0),
                Math.clamp(point.pitch() + (path.relative ? camera.xRot() : 0), -90, 90),
                point.roll(), point.fovScale(), point.fovOffset()), weight(t));
        lastRoll = result.roll();
        angleSamples++;
        return result;
    }

    private float weight(double time) {
        if (fade == 0) return 1;
        float t = (float) Math.clamp(Math.min(time, duration - time) / fade, 0, 1);
        return t * t * (3 - 2 * t);
    }

    void angles(@NonNull ViewportEvent.ComputeCameraAngles event) {
        if (path != null) return;
        double t = age + event.getPartialTick();
        float w = weight(t);
        float amplitude = (float) (shake * (1 - t / duration));
        event.setYaw(event.getYaw() + w * (yaw + amplitude * (float) Math.sin(t * 1.71)));
        event.setPitch(event.getPitch() + w * (pitch + amplitude * (float) Math.sin(t * 2.37)));
        event.setRoll(event.getRoll() + w * roll);
        lastRoll = event.getRoll();
        angleSamples++;
    }

    void fov(@NonNull ViewportEvent.ComputeFov event) {
        double time = age + event.getPartialTick();
        if (path != null) event.setFOV((float) path.sample(time).fieldOfView(event.getFOV(), weight(time)));
        else event.setFOV(Math.clamp(event.getFOV() * (1 + (fov - 1) * weight(time)), 1f, 175f));
        lastFov = (float) event.getFOV();
        fovSamples++;
    }

    double distance(double current) {
        return path == null && distance > 0 ? current + (distance - current) * weight(age) : current;
    }
}
