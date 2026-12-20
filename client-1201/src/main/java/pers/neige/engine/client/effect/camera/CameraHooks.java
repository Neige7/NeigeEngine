package pers.neige.engine.client.effect.camera;

import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.mixin.CameraAccess;

public final class CameraHooks {
    private static @NonNull Supplier<CameraTrack> current = () -> null;
    private static float roll;
    private static float fov = 70;

    private CameraHooks() {}

    static void register(@NonNull IEventBus bus, @NonNull Supplier<CameraTrack> active) {
        current = active;
        bus.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            val camera = event.getCamera();
            roll = event.getRoll();
            if (active.get() == null) return;
            val pose = NeigeEngineMod.cameraPose(camera, (float) event.getPartialTick());
            if (pose == null) return;
            ((CameraAccess) camera).neigeengine$position(pose.x(), pose.y(), pose.z());
            event.setYaw(pose.yaw());
            event.setPitch(pose.pitch());
            event.setRoll(pose.roll());
            roll = pose.roll();
        });
        bus.addListener((ViewportEvent.ComputeFov event) -> {
            if (event.usedConfiguredFov()) fov = (float) event.getFOV();
        });
    }

    public static double distance(double value) {
        val track = current.get();
        return track == null ? value : track.distance(value);
    }
    public static float roll() { return roll; }
    public static float fov() { return fov; }
}
