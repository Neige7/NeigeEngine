package pers.neige.engine.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.GifFacing;
import static org.junit.jupiter.api.Assertions.*;

class GifFacingTest {
    @Test void bundledExamplesKeepTheirOrientationOnTheWire(@TempDir @NonNull Path root) throws IOException {
        ConfigFolder.GIFS.install(root, Logger.getAnonymousLogger());
        val catalog = ConfigFolder.loadPresets(root);
        for (val id : List.of("demo-flare", "demo-fixed-flare")) {
            val data = catalog.getConfigurationSection(id).getValues(false);
            assertEquals("gif", data.get("type"));
            val packet = NbtCodec.decode(NbtCodec.encode(NbtCompound.fromMap(data)));
            val expected = id.equals("demo-flare") ? new GifFacing(false, 0, 0, 0) : new GifFacing(true, 30, 15, 20);
            assertEquals(expected, GifFacing.parse(packet.toJava()));
        }
    }

    @Test void GifsKeepQuotedRollWithoutAffectingOtherPresets(@TempDir @NonNull Path root) throws IOException {
        val source = Files.createDirectory(root.resolve("gifs")).resolve("old.yml");
        Files.writeString(source, """
            flare:
              type: gif
              roll: '22.5'
            """);
        Files.writeString(Files.createDirectory(root.resolve("cameras")).resolve("test.yml"), """
            camera:
              yaw: 14
            """);
        val catalog = ConfigFolder.loadPresets(root);
        assertEquals(new GifFacing(false, 0, 0, 22.5f),
            GifFacing.parse(catalog.getConfigurationSection("flare").getValues(false)));
        assertEquals(14, catalog.getConfigurationSection("camera").getInt("yaw"));
        Files.writeString(source, "broken:\n  type: gif\n  facing: fixed\n  pitch: 91\n");
        val error = assertThrows(IOException.class, () -> ConfigFolder.loadPresets(root));
        assertTrue(error.getMessage().contains("old.yml") && error.getMessage().contains("broken")
            && error.getMessage().contains("pitch"));
        assertTrue(catalog.contains("flare"));
    }

    @Test void invalidFacingCannotSilentlyFallBackToCamera(@TempDir @NonNull Path root) throws IOException {
        val source = Files.createDirectory(root.resolve("gifs")).resolve("bad.yml");
        for (val invalid : List.of("facing:", "facing: true", "facing: auto", "yaw: 0", "facing: camera\n  pitch: 1",
            "facing: fixed\n  yaw:", "facing: fixed\n  yaw: .inf", "facing: fixed\n  pitch: -90.1",
            "facing: fixed\n  pitch: .NaN", "roll: false", "roll: []", "roll: bad", "roll: null")) {
            Files.writeString(source, "sign:\n  " + invalid + "\n");
            val error = assertThrows(IOException.class, () -> ConfigFolder.loadPresets(root), invalid);
            assertTrue(error.getMessage().contains("bad.yml") && error.getMessage().contains("sign"), invalid);
        }
    }
}
