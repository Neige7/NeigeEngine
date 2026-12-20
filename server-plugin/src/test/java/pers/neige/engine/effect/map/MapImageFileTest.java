package pers.neige.engine.effect.map;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.network.MapImage;
import static org.junit.jupiter.api.Assertions.*;

class MapImageFileTest {
    private static final String FILE = "\ufeff# 🧭 北朝上\r\nother:\r\n  enabled: false\r\n  offset-x: 3\r\n"
        + "'town':\r\n  enabled: true\r\n  image:\r\n    texture: 'neigeengine:maps/town.png'\r\n"
        + "    blocks-per-pixel: 0.5\r\n    offset-z: 4 # 南\r\n    offset-x: -1.25 # 西";
    private static final MapImage IMAGE = new MapImage("neigeengine:maps/town.png", .5, -1.25, 4);

    @Test void writesOnlyTheTwoScalarValuesAndRejectsConcurrentEditors(@TempDir Path root) throws Exception {
        val path = Files.createDirectories(root.resolve("maps/town")).resolve("nested.yaml");
        Files.writeString(path, FILE);
        val map = MapPolicy.load(root, PlayerAccessTest.COMPILER).getFirst();
        assertEquals(IMAGE, map.image().get());
        assertEquals(IMAGE, MapImage.read(IMAGE.data()));
        val original = map.file().fingerprint();
        val next = IMAGE.at(10.25, -8);
        val changed = map.file().prepare(original, "town", IMAGE, next);
        map.file().save(original, changed);
        assertEquals(FILE.replace("4 # 南", "-8 # 南").replace("-1.25 # 西", "10.25 # 西"), Files.readString(path));
        assertEquals(next, MapPolicy.load(root, PlayerAccessTest.COMPILER).getFirst().image().get());
        assertThrows(IOException.class, () -> map.file().save(original, changed));
        assertEquals(1, path.getParent().toFile().list().length);
    }

    @Test void externalEditAndSharedYamlAnchorsDoNotGetOverwritten(@TempDir Path root) throws Exception {
        val path = root.resolve("file.yml");
        Files.writeString(path, FILE);
        val file = new MapImageFile(path);
        val changed = file.prepare(file.fingerprint(), "town", IMAGE, IMAGE.at(2, 2));
        Files.writeString(path, FILE + "\n# external edit");
        assertThrows(IOException.class, () -> file.save(file.fingerprint(), changed));
        assertThrows(IOException.class, () -> file.prepare(file.fingerprint(), "town", IMAGE, IMAGE.at(2, 2)));
        assertTrue(Files.readString(path).endsWith("# external edit"));
        val anchored = "defaults: &base {offset-x: -1.25, offset-z: 4}\ntown: {image: *base}\n";
        assertThrows(IOException.class, () -> MapImageFile.patch(anchored, "town", IMAGE, IMAGE.at(0, 0)));
        val duplicate = "town: {image: {offset-x: -1.25, offset-x: -1.25, offset-z: 4}}";
        assertThrows(IOException.class, () -> MapImageFile.patch(duplicate, "town", IMAGE, IMAGE.at(0, 0)));
    }

    @Test void inlineMappingAndRepeatedNames() throws Exception {
        val source = "town: {image: {offset-x: -1.25, offset-z: 4}} # precise\nother: {image: {offset-x: -1.25, offset-z: 4}}";
        assertEquals(source.replaceFirst("-1.25", "0"), MapImageFile.patch(source, "town", IMAGE, IMAGE.at(0, 4)));
    }

    @Test void invalidScalePathOrOffsetsRejectTheCatalog() throws Exception {
        for (val invalid : new String[] {"blocks-per-pixel: 0", "blocks-per-pixel: 'oops'", "texture: ../bad.png",
                "offset-z: .nan", "offset-x: 30000001"}) {
            val cfg = new YamlConfiguration();
            val key = invalid.split(":")[0];
            cfg.loadFromString(FILE.substring(1).replaceFirst("    " + key + ": [^\\r\\n]+", "    " + invalid));
            assertThrows(IOException.class, () -> MapPolicy.load(cfg, PlayerAccessTest.COMPILER), invalid);
        }
        assertThrows(IllegalArgumentException.class, () -> IMAGE.at(Double.NaN, 10));
        assertThrows(IllegalArgumentException.class, () -> IMAGE.at(0, Double.POSITIVE_INFINITY));
    }
}
