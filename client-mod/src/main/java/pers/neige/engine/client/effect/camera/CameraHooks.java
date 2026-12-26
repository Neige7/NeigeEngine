package pers.neige.engine.client.effect.camera;

import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import pers.neige.engine.client.mixin.CameraInputAccess;

final class CameraHooks {
    private CameraHooks() {}
    static void register(@NonNull IEventBus bus, @NonNull Supplier<CameraTrack> current) {
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, MovementInputUpdateEvent.class, event -> {
            if (event.getEntity() != Minecraft.getInstance().player || !CameraMovement.locked()) return;
            val input = event.getInput();
            input.keyPresses = Input.EMPTY;
            ((CameraInputAccess) (Object) input).neigeengine$movement(Vec2.ZERO);
        });
        bus.addListener((CalculateDetachedCameraDistanceEvent event) -> {
            val track = current.get();
            if (track != null) event.setDistance((float) track.distance(event.getDistance()));
        });
    }
}
