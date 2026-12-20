package pers.neige.engine.client.effect.camera;

import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;

final class CameraHooks {
    private CameraHooks() {}
    static void register(@NonNull IEventBus bus, @NonNull Supplier<CameraTrack> current) {
        bus.addListener((CalculateDetachedCameraDistanceEvent event) -> {
            val track = current.get();
            if (track != null) event.setDistance((float) track.distance(event.getDistance()));
        });
    }
}
