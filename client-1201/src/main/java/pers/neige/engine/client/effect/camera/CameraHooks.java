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
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
            (net.minecraftforge.client.event.MovementInputUpdateEvent event) -> {
                if (event.getEntity() != net.minecraft.client.Minecraft.getInstance().player || !CameraMovement.locked()) return;
                val input = event.getInput();
                input.leftImpulse = input.forwardImpulse = 0;
                input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
            });
        bus.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            val camera = event.getCamera();
            roll = event.getRoll();
            val pose = NeigeEngineMod.cameraPose(camera, (float) event.getPartialTick());
            if (pose == null) {
                if (CameraImpact.sample(camera)) {
                    event.setPitch(event.getPitch() + CameraImpact.pitch());
                    event.setRoll(roll += CameraImpact.roll());
                }
                return;
            }
            CameraImpact.stop("*");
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
