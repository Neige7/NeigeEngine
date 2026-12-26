package pers.neige.engine.common.network;

import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class ScenePlacementTest {
    private static ScenePlacement example(UUID target) {
        return new ScenePlacement(UUID.randomUUID(), target, 1.25, -2, 3.25,
            1, -.125, 0, 45, -10, .25, 2, 1, .25, 30, target != null);
    }

    @Test void absoluteAndRelativePositionsRoundTrip() throws IOException {
        for (var scene : new ScenePlacement[]{example(null), example(UUID.randomUUID())}) {
            var decoded = NbtCodec.decode(NbtCodec.encode(scene.data()));
            assertEquals(scene, ScenePlacement.read(decoded));
            assertEquals(scene.target() == null, decoded.contains("x"));
            assertEquals(scene.target() != null, decoded.contains("dx"));
        }
    }

    @Test void ambiguousOrMissingAnchorsAreRejected() {
        var world = example(null).data();
        var relative = example(UUID.randomUUID()).data();
        assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(world.putDouble("dy", 0)));
        assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(relative.putDouble("z", 0)));
        var incomplete = new NbtCompound().putString("instance", UUID.randomUUID().toString())
            .putInt("scene-ticks", 2).putDouble("x", 10).putDouble("z", 8);
        assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(incomplete));
        assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(example(null).data().putBoolean("body", true)));
    }

    @Test void lifetimeScaleAndVelocityAreBounded() {
        for (var ticks : new int[]{0, -1, 72001}) {
            assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(example(null).data().putInt("scene-ticks", ticks)));
        }
        for (var bad : new double[]{Double.NEGATIVE_INFINITY, Double.NaN, 129}) {
            assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(example(null).data().putDouble("sx", bad)));
            assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(example(null).data().putDouble("vz", bad)));
        }
        assertThrows(IllegalArgumentException.class, () -> ScenePlacement.read(example(UUID.randomUUID()).data().putDouble("dx", 1025)));
        assertEquals(72000, ScenePlacement.read(example(null).data().putInt("scene-ticks", 72000)).ticks());
    }
}
