package pers.neige.engine.effect.map;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapPolicyTest {
    @Test
    void disabledByDefaultAndOnlyPublicSettingsAreSent() throws Exception {
        val yaml = new YamlConfiguration();
        yaml.loadFromString("initial: {}\nrestricted:\n  enabled: true\n  world: town\n  permission: test.map\n"
            + "  radius: 10000\n  columns-per-tick: 10000\n  markers:\n    town: {x: 5, y: 64, z: 4}\n");
        val loaded = MapPolicy.load(yaml, PlayerAccessTest.COMPILER);
        assertEquals(1, loaded.size());
        val map = loaded.getFirst();
        assertFalse(map.allows("other", key -> true));
        assertFalse(map.allows("town", key -> false));
        assertTrue(map.allows("town", rule -> rule.id().equals("restricted")));
        assertFalse(map.data().contains("permission"));
        assertFalse(map.data().contains("world"));
        assertEquals(48, map.data().getInt("radius", 0));
        assertEquals(256, map.data().getInt("columns-per-tick", 0));
        assertFalse(map.data().getBoolean("disk-cache", true));
        assertFalse(map.data().getBoolean("edge-arrows", true));
        assertEquals(1, map.data().getInt("max-zoom", 0));
        assertEquals(64, map.data().getCompound("markers").getCompound("town").getDouble("y", 0));
    }

    @Test
    void clampsHistoryZoomAndHealthTextureDimensions() throws Exception {
        val yaml = new YamlConfiguration();
        yaml.loadFromString("map:\n  enabled: true\n  disk-cache: true\n  cache-version: -5\n  max-zoom: 7\n"
            + "  health-width: 100000\n  health-height: -3\n  health-texture: 'test:fill.png'\n");
        val data = MapPolicy.load(yaml, PlayerAccessTest.COMPILER).getFirst().data();
        assertTrue(data.getBoolean("disk-cache", false));
        assertEquals(1, data.getInt("cache-version", 0));
        assertEquals(4, data.getInt("max-zoom", 0));
        assertEquals(96, data.getInt("health-width", 0));
        assertEquals(3, data.getInt("health-height", 0));
        assertEquals("test:fill.png", data.getString("health-texture", ""));
    }

    @Test
    void markerRequiresAllThreeCoordinates() throws Exception {
        val yaml = new YamlConfiguration();
        yaml.loadFromString("broken:\n  enabled: true\n  markers:\n    point: {x: 4, z: 2}\n");
        assertThrows(IOException.class, () -> MapPolicy.load(yaml, PlayerAccessTest.COMPILER));
    }
}
