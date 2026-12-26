package pers.neige.engine.common.network;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;

class WeaponActionCommandTest {
    private static NbtCompound packet(String phase, String hand, String item) {
        return new WeaponActionCommand(UUID.fromString("c414e8c8-7c6a-4f43-b05f-4c6c47367b9e"), 7,
            phase, hand, item).writeTo(new NbtCompound());
    }

    @Test void acceptsOnlyBoundedActionDataAndRoundTrips() {
        var command = WeaponActionCommand.parse(packet("release", "main", "minecraft:bow"));
        assertNotNull(command);
        assertEquals(7, command.sequence());
        assertEquals("release", command.phase());
        assertEquals("minecraft:bow", command.item());
        assertEquals(command, WeaponActionCommand.parse(command.writeTo(new NbtCompound())));
        assertNotNull(WeaponActionCommand.parse(packet("cancel", "off", "demo:moon_spear")));
        assertNotNull(WeaponActionCommand.parse(packet("charge", "main", "minecraft:crossbow")));
    }

    @Test void projectileIsBoundToReleaseAndRequiresCanonicalUuidAndLongSequence() throws Exception {
        var id = UUID.randomUUID();
        var data = packet("release", "main", "minecraft:bow").putString("projectile", id.toString());
        var command = WeaponActionCommand.parse(data);
        assertNotNull(command);
        assertEquals(id, command.projectile());
        var wire = pers.neige.engine.common.nbt.NbtCodec.encode(command.writeTo(new NbtCompound()));
        assertEquals(command, WeaponActionCommand.parse(pers.neige.engine.common.nbt.NbtCodec.decode(wire)));
        assertNull(WeaponActionCommand.parse(data.putString("phase", "charge")));
        assertNull(WeaponActionCommand.parse(data.putString("phase", "release").putString("projectile", "1-2-3-4-5")));
        assertNull(WeaponActionCommand.parse(packet("cancel", "main", "minecraft:bow").putInt("sequence", 1)));
        assertNull(WeaponActionCommand.parse(packet("release", "off", "minecraft:bow").putString("target", "1-2-3-4-5")));
    }

    @Test void rejectsInvalidSequencePhaseHandItemAndTarget() {
        assertNull(WeaponActionCommand.parse(new NbtCompound().putString("target", "bad")
            .putLong("sequence", 1).putString("phase", "release").putString("hand", "main")
            .putString("item", "minecraft:bow")));
        assertThrows(IllegalArgumentException.class, () -> new WeaponActionCommand(UUID.randomUUID(), 0,
            "charge", "main", "minecraft:bow"));
        for (String phase : new String[]{"swing", "", "release ", "cancel\n"}) {
            assertThrows(IllegalArgumentException.class, () -> packet(phase, "main", "minecraft:bow"));
        }
        for (String hand : new String[]{"any", "right", "", "main-hand"}) {
            assertThrows(IllegalArgumentException.class, () -> packet("release", hand, "minecraft:bow"));
        }
        for (String item : new String[]{"", "bow", "minecraft:", "Minecraft:bow", "bad/slash:bow", "minecraft:bow extra", "x".repeat(129)}) {
            assertThrows(IllegalArgumentException.class, () -> packet("release", "main", item));
        }
    }
}
