package pers.neige.engine.client.map;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MapArchiveTest {
    @TempDir Path root;
    private final @NonNull UUID player = UUID.randomUUID();

    private @NonNull MapArchive archive(int version) {
        return MapArchive.create(root, "server", player, "server-world", "overworld", "town", "26.3", 1, version);
    }

    @Test
    void foldingKeepsSessionColumnsUntilTheWorldChanges() {
        val history = new SurfaceHistory();
        history.start(4);
        assertTrue(history.record(-12, 0, 123));
        assertTrue(history.hide());
        assertTrue(history.hide());
        assertEquals(123, history.color(-12, 0));
        history.stop();
        history.start(4);
        assertEquals(0, history.color(-12, 0));
    }

    @Test
    void foldingADiskMapStillSavesAndReleasesItsColumns() {
        val history = new SurfaceHistory();
        val cache = archive(1);
        history.configure(cache, true);
        history.start(4);
        cache.load().join(); // FIFO barrier for the history read.
        assertTrue(history.tick(1));
        assertTrue(history.record(-12, 0, 123));
        assertFalse(history.hide());
        assertEquals(0, history.color(-12, 0));
        assertEquals(123, cache.load().join().atlas().color(-12, 0));
    }

    @Test
    void unknownColumnsStayBlankAndOldTilesAreEvicted() {
        val atlas = new SurfaceAtlas();
        for (int i = 0; i <= SurfaceAtlas.MAX_TILES; i++) atlas.record(-i * 16, -1, 123);
        assertEquals(SurfaceAtlas.MAX_TILES, atlas.columns);
        assertEquals(0, atlas.color(0, -1));
        assertEquals(0, atlas.color(-15, -1));
        assertEquals(123, atlas.color(-16, -1));
        assertTrue(atlas.record(-16, -1, 0));
        assertFalse(atlas.record(-16, -1, 0));
        assertEquals(0, atlas.color(-16, -1));
    }

    @Test
    void snapshotsSurviveReconnectAndRejectSwappedOrCorruptedFiles() throws Exception {
        val cache = archive(1);
        val atlas = new SurfaceAtlas();
        atlas.record(-1, -17, 0xff885599);
        val saved = cache.save(atlas);
        atlas.record(-1, -17, 0xff000000);
        val result = cache.load().join();
        assertTrue(saved.join());
        assertEquals("loaded", result.status());
        assertEquals(0xff885599, result.atlas().color(-1, -17));
        assertEquals(0, result.atlas().color(-2, -17));
        assertEquals("empty", archive(2).load().join().status());
        Files.copy(cache.file(), archive(2).file());
        assertEquals("read-failed", archive(2).load().join().status());
        val bytes = Files.readAllBytes(cache.file());
        bytes[bytes.length - 5] ^= 4;
        Files.write(cache.file(), bytes);
        assertEquals("read-failed", cache.load().join().status());
        Files.write(cache.file(), new byte[MapArchive.MAX_BYTES + 1]);
        assertEquals(0, cache.load().join().atlas().columns);
    }

    @Test
    void scopesIsolateAccountsWorldsDimensionsAndVersions() {
        val original = archive(1);
        assertNotEquals(original, MapArchive.create(root, "other", player, "server-world", "overworld", "town", "26.3", 1, 1));
        assertNotEquals(original, MapArchive.create(root, "server", UUID.randomUUID(), "server-world", "overworld", "town", "26.3", 1, 1));
        assertNotEquals(original, MapArchive.create(root, "server", player, "server-world", "nether", "town", "26.3", 1, 1));
        assertNotEquals(original, MapArchive.create(root, "server", player, "other-world", "overworld", "town", "26.3", 1, 1));
        assertNotEquals(original, MapArchive.create(root, "server", player, "server-world", "overworld", "town", "1.20.1", 1, 1));
        assertNotEquals(original, MapArchive.create(root, "server", player, "server-world", "overworld", "town", "26.3", 2, 1));
        assertNotEquals(original, MapArchive.create(root, "server", player, "server-world", "overworld", "other", "26.3", 1, 1));
    }

    @Test
    void limitAndRevocationOnlyTouchOwnedFilesInScope() throws Exception {
        val sentinel = Files.writeString(root.resolve("notes.map"), "kept");
        val atlas = new SurfaceAtlas();
        atlas.record(20, 5, 17);
        for (int i = 0; i <= MapArchive.MAX_FILES; i++) assertTrue(archive(i).save(atlas).join());
        try (val files = Files.list(root)) {
            assertEquals(MapArchive.MAX_FILES + 1, files.count());
        }
        val other = MapArchive.create(root, "server", player, "other-world", "overworld", "town", "26.3", 1, 1);
        assertTrue(other.save(atlas).join());
        val pending = archive(1).save(atlas);
        assertTrue(archive(1).purge().join());
        assertTrue(pending.join());
        assertEquals("empty", archive(1).load().join().status());
        assertTrue(Files.exists(other.file()));
        assertTrue(Files.exists(sentinel));
    }

    @Test
    void failedWritesLeaveMemoryUsable() throws Exception {
        val atlas = new SurfaceAtlas();
        atlas.record(7, 5, 17);
        val file = Files.createFile(root.resolve("not-directory"));
        val cache = new MapArchive(file, UUID.randomUUID(), UUID.randomUUID());
        assertFalse(cache.save(atlas).join());
        assertEquals(17, atlas.color(7, 5));
    }
}
