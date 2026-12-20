package pers.neige.engine.client.effect.camera;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.network.CameraCommand;
import static org.junit.jupiter.api.Assertions.*;

class CameraDraftFilesTest {
    private static final @NonNull String DIRECTORY = "neige-engine/resources/camera-drafts";

    private static @NonNull CameraDraft shot() {
        val result = new CameraDraft();
        assertTrue(result.capture(new CameraPath.Pose(-30_000_000, 68.25, 109.5, 174, -90, -156, 0.1f), 10, null));
        assertTrue(result.capture(new CameraPath.Pose(8.5, 219.4, -9, -175, 88, 159, 2), 11, new CameraCommand.Mark(25)));
        assertTrue(result.finish());
        assertTrue(result.edit(new CameraCommand.Edit(0, "tick", 4)));
        assertTrue(result.edit(new CameraCommand.Edit(25, "roll", 720.35)));
        return result;
    }

    @Test
    void roundTripPreservesEditsAndInterpolation(@TempDir @NonNull Path game) throws IOException {
        val original = shot().replay();
        CameraDraftFiles.export(game, "Shot-01", original);
        val loaded = CameraDraftFiles.load(game, "Shot-01");
        val replay = loaded.replay();
        assertEquals(original.toJava(), replay.toJava());
        assertEquals(26, replay.getInt("duration-ticks", -1));
        val before = new CameraPath(original, 26);
        val after = new CameraPath(replay, 26);
        for (double tick : new double[]{0, 4, 5.5, 14.375, 25, 25.99}) {
            assertEquals(before.sample(tick), after.sample(tick));
        }
        assertTrue(loaded.edit(new CameraCommand.Edit(4, "yaw", 70)));
        assertTrue(loaded.remove(25));
    }

    @Test
    void largestDraftAndFinalTickFitTheFileLimit(@TempDir @NonNull Path game) throws IOException {
        val draft = new CameraDraft();
        val pose = new CameraPath.Pose(0.0000000000000012345, Double.MIN_VALUE, -30_000_000, 177, 44, 18, 0.9f);
        assertTrue(draft.capture(pose, 0, null));
        for (int i = 1; i < 512; i++) {
            assertTrue(draft.capture(pose, i, new CameraCommand.Mark(i == 511 ? CameraCommand.MAX_TICK : i)));
        }
        draft.finish();
        CameraDraftFiles.export(game, "limit", draft.replay());
        val result = CameraDraftFiles.load(game, "limit");
        assertEquals(512, result.size());
        assertEquals(72_000, result.replay().getInt("duration-ticks", -1));
    }

    @Test
    void incompleteAndMalformedFilesAreRejected(@TempDir @NonNull Path game) throws IOException {
        val file = Files.createDirectories(game.resolve(DIRECTORY)).resolve("bad.json");
        val frame = "{\"tick\":0,\"x\":1,\"y\":2,\"z\":3,\"yaw\":40,\"pitch\":0,\"roll\":0,\"fov-scale\":1}";
        val data = "{\"space\":\"world\",\"smooth\":false,\"duration-ticks\":3,\"path\":["
            + frame + "," + frame.replace("\"tick\":0", "\"tick\":2") + "]}";
        Files.writeString(file, data);
        assertEquals(2, CameraDraftFiles.load(game, "bad").size());
        for (val bad : List.of(data + "[]", data.substring(0, data.length() - 1),
            data.replace("world", "relative"), data.replace("false", "true"),
            data.replace("\"smooth\":false,", ""), data.replace("\"smooth\":false,", "\"smooth\":false,\"smooth\":false,"),
            data.replace("ticks\":3", "ticks\":4"), data.replace("tick\":2", "tick\":0"),
            data.replace("tick\":2", "tick\":1.5"), data.replace("tick\":0", "tick\":3"),
            data.replace("pitch\":0", "pitch\":91"), data.replace("x\":1", "x\":1e999"),
            data.replace("x\":1", "x\":\"1\""), data.replace("x\":1", "x\":1,\"x\":1"),
            data.replace("\"x\":1,", ""), data.replace("scale\":1", "scale\":0"))) {
            assertNotEquals(data, bad);
            Files.writeString(file, bad);
            assertThrows(IllegalArgumentException.class, () -> CameraDraftFiles.load(game, "bad"));
        }
        Files.write(file, new byte[]{(byte) 0xFF});
        assertThrows(IllegalArgumentException.class, () -> CameraDraftFiles.load(game, "bad"));
        Files.writeString(file, data + " ".repeat(256 * 1024));
        assertThrows(IllegalArgumentException.class, () -> CameraDraftFiles.load(game, "bad"));
    }

    @Test
    void refusesTraversalDeviceNamesAndOverwrite(@TempDir @NonNull Path game) throws IOException {
        val shot = shot().replay();
        for (val name : List.of("", "..", "../outside", "sub/name", "a\\b", "C:drive", "a.", "x:stream", "aux",
            "NUL", "CoM1", "lpt8", "prn", "con", "name.json", " ".repeat(12), "x".repeat(49))) {
            assertThrows(IllegalArgumentException.class, () -> CameraDraftFiles.export(game, name, shot));
            assertThrows(IllegalArgumentException.class, () -> CameraDraftFiles.load(game, name));
        }
        assertFalse(Files.exists(game.resolve("neige-engine")));
        val directory = Files.createDirectories(game.resolve(DIRECTORY));
        val existing = Files.writeString(directory.resolve("existing.json"), "leave unchanged");
        assertThrows(FileAlreadyExistsException.class, () -> CameraDraftFiles.export(game, "existing", shot));
        assertEquals("leave unchanged", Files.readString(existing));
        assertThrows(IllegalArgumentException.class, () -> CameraCommand.parse("export existing"));
        assertThrows(IllegalArgumentException.class, () -> CameraCommand.parse("load existing"));
    }

    @Test
    void rejectsRedirectedResourceDirectories(@TempDir @NonNull Path game) throws IOException {
        val other = Files.createDirectory(game.resolve("outside"));
        val directory = game.resolve("neige-engine");
        try {
            Files.createSymbolicLink(directory, other);
        } catch (IOException | UnsupportedOperationException restricted) {
            // Windows may not grant symlink creation. Still check a non-directory in the same position.
            Files.createFile(directory);
        }
        assertThrows(IOException.class, () -> CameraDraftFiles.export(game, "bad", shot().replay()));
        assertThrows(IOException.class, () -> CameraDraftFiles.load(game, "bad"));
        assertFalse(Files.exists(other.resolve("resources")));
    }
}
