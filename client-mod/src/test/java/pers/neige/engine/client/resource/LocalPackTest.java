package pers.neige.engine.client.resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.resource.ResourceDescriptor;
import pers.neige.engine.common.resource.ResourceHash;
import static org.junit.jupiter.api.Assertions.*;

class LocalPackTest {
    private static final String KEY = "assets/neigeengine/textures/icon.png";
    private static final String OTHER = "assets/example.net/animations/wave.json";
    private static final String DEFAULT = "neige-engine/local-pack";
    @TempDir Path game;

    private Path write(String name, String data) throws IOException {
        Path file = game.resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, data);
    }

    private void configure(String path) throws IOException {
        write("neige-engine/local-pack.properties", "path=" + path + "\n");
    }

    private static ResourceDescriptor descriptor(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new ResourceDescriptor(KEY, ResourceHash.sha256(bytes), bytes.length, "", "");
    }

    @Test
    void missingAndLooseDefaultDoNotCreateOrRewriteFiles() throws IOException {
        assertNull(LocalPackFiles.find(game));
        assertFalse(Files.exists(game.resolve("neige-engine")));
        write(DEFAULT + "/" + KEY, "base");
        write(DEFAULT + "/" + OTHER, "挥手");
        write(DEFAULT + "/assets/Invalid/textures/a.png", "skip");
        write(DEFAULT + "/assets/example.net/Bad Name.png", "skip");
        var pack = LocalPackFiles.find(game);
        assertNotNull(pack);
        assertEquals(Set.of("neigeengine", "example.net"), pack.assets().keySet());
        assertEquals(Set.of("animations/wave.json"), pack.assets().get("example.net"));
        assertFalse(Files.exists(pack.root().resolve("pack.mcmeta")));
        try (var in = pack.open(KEY)) {
            assertTrue(ResourceOverlay.matches(in, descriptor("base")));
        }
        assertThrows(IOException.class, () -> pack.open("../../outside"));
    }

    @Test
    void configurationIsLocalUtf8AndRescannedOnReload() throws IOException {
        configure("packs/本地素材");
        write(DEFAULT + "/" + KEY, "unused");
        write("packs/本地素材/" + OTHER, "one");
        String meta = "{\"pack\":{\"pack_format\":15,\"description\":\"示例\"}}";
        write("packs/本地素材/pack.mcmeta", meta);
        var first = LocalPackFiles.find(game);
        assertNotNull(first);
        assertEquals(Set.of("example.net"), first.assets().keySet());
        try (var input = first.open("pack.mcmeta")) {
            assertEquals(meta, new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
        configure(DEFAULT);
        assertEquals(Set.of("neigeengine"), LocalPackFiles.find(game).assets().keySet());
        assertEquals(Set.of("example.net"), first.assets().keySet());
    }

    @Test
    void rejectsMissingAbsoluteTraversalAndWritableCacheEvenWhenDefaultExists() throws IOException {
        write(DEFAULT + "/" + KEY, "base");
        write("neige-engine/resources/" + KEY, "old");
        write("plain", "file");
        for (var path : List.of("", "absent", "plain", ".", "../outside", "neige-engine",
            "neige-engine/resources", "neige-engine/resources/files", "packs/../" + DEFAULT,
            game.resolve(DEFAULT).toString().replace('\\', '/'), "C:/other", "//host/pack")) {
            configure(path);
            assertNull(LocalPackFiles.find(game), path);
        }
    }

    @Test
    void aFileReplacedAfterDiscoveryCannotEscapeThePack() throws IOException {
        Path file = write(DEFAULT + "/" + KEY, "base");
        var pack = LocalPackFiles.find(game);
        Files.delete(file);
        assertThrows(IOException.class, () -> pack.open(KEY));
        Path other = write("elsewhere", "replacement");
        try {
            Files.createSymbolicLink(file, other);
        } catch (IOException | UnsupportedOperationException unsupported) {
            return; // Windows may require a separate privilege to create links.
        }
        assertThrows(IOException.class, () -> pack.open(KEY));
        assertNull(LocalPackFiles.find(game));
    }

    @Test
    void digestDoesNotBufferTheEntireAsset() throws IOException {
        var payload = "x".repeat(131072);
        try (var in = new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8)) {
            @Override public byte[] readNBytes(int n) {
                throw new AssertionError("unexpected whole-file allocation");
            }
        }) {
            assertTrue(ResourceOverlay.matches(in, descriptor(payload)));
        }
    }

    @Test
    void onlyExactLengthAndDigestMatch() throws IOException {
        var expected = descriptor("base");
        assertFalse(ResourceOverlay.matches(game.resolve("absent"), expected));
        for (String value : List.of("b", "BASE", "base!")) {
            assertFalse(ResourceOverlay.matches(new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)), expected));
        }
        Path file = write("file", "base");
        assertFalse(ResourceOverlay.matches(file, new ResourceDescriptor(KEY, "", 4, "", "")));
        assertFalse(ResourceOverlay.matches(file, new ResourceDescriptor(KEY, "0".repeat(64), 4, "", "")));
        assertTrue(ResourceOverlay.matches(file, expected));
    }

    @Test
    void staleCacheCannotShadowABaseHitOrSurviveWithdrawal() throws IOException {
        Path cache = write("neige-engine/resources/" + KEY, "old!");
        var manifest = Map.of(KEY, descriptor("base"));
        var previous = ResourceOverlay.snapshot(Map.of(KEY, descriptor("old!")), Set.of(), Set.of(),
            file -> ResourceOverlay.matches(cache, file));
        assertEquals(Set.of(KEY), previous);
        assertEquals(Set.of(OTHER), ResourceOverlay.snapshot(manifest, Set.of(), Set.of(OTHER),
            file -> ResourceOverlay.matches(cache, file)));
        Files.writeString(cache, "base");
        assertEquals(Set.of(KEY), ResourceOverlay.snapshot(manifest, Set.of(), Set.of(),
            file -> ResourceOverlay.matches(cache, file)));
        assertTrue(ResourceOverlay.snapshot(manifest, Set.of(KEY), Set.of(), ignored -> true).isEmpty());
        assertTrue(ResourceOverlay.snapshot(Map.of(), Set.of(), Set.of(), ignored -> true).isEmpty());
        assertEquals(Set.of(KEY), previous);
    }

    @Test
    void explicitImportCoexistsWithVerifiedAndStaleDownloadsAcrossReloads() throws IOException {
        String old = "assets/neigeengine/textures/old.png";
        String good = "assets/neigeengine/textures/good.png";
        var expected = descriptor("base");
        var manifest = Map.of(KEY, expected,
            old, new ResourceDescriptor(old, expected.hash(), 4, "", ""),
            good, new ResourceDescriptor(good, expected.hash(), 4, "", ""));
        var cache = game.resolve("neige-engine/resources");
        write("neige-engine/resources/" + KEY, "edit");
        write("neige-engine/resources/" + old, "old!");
        write("neige-engine/resources/" + good, "base");
        java.util.function.Predicate<ResourceDescriptor> cached =
            file -> ResourceOverlay.matches(cache.resolve(file.path()), file);
        var imports = new java.util.HashSet<>(Set.of(KEY));
        assertFalse(cached.test(expected));
        var first = ResourceOverlay.snapshot(manifest, Set.of(KEY), imports, cached);
        assertEquals(Set.of(KEY, good), first);
        assertEquals(first, ResourceOverlay.snapshot(manifest, Set.of(), imports, cached));

        // Removing the development file and refreshing drops its override, even if the copy remains.
        imports.clear();
        assertEquals(Set.of(good), ResourceOverlay.snapshot(manifest, Set.of(), imports, cached));
        Files.writeString(cache.resolve(KEY), "base");
        assertEquals(Set.of(KEY, good), ResourceOverlay.snapshot(manifest, Set.of(), imports, cached));
        assertEquals(Set.of(KEY, good), first);
    }

    @Test
    void reconnectClearsSessionStateWithoutTurningAnImportIntoADownloadHit() {
        var overlay = new ResourceOverlay();
        var imports = Set.of(KEY);
        var manifest = Map.of(KEY, descriptor("base"));
        overlay.select(true, false, () -> true);
        overlay.replaceBaseHits(Set.of(OTHER));
        assertTrue(overlay.developmentCovers(true, false, imports.contains(KEY)));
        assertFalse(overlay.developmentCovers(true, false, imports.contains(OTHER)));
        overlay.uncheck();
        assertFalse(overlay.developmentCovers(true, false, true));
        assertTrue(overlay.developmentCovers(false, true, true));
        overlay.disconnect();
        assertFalse(overlay.fromBase(OTHER));
        assertFalse(overlay.temporary());
        assertFalse(overlay.developmentCovers(false, false, true));
        overlay.select(true, false, () -> true);
        assertTrue(overlay.temporary());
        assertTrue(overlay.developmentCovers(true, false, true));
        assertEquals(imports, ResourceOverlay.snapshot(manifest, Set.of(KEY), imports, ignored -> false));
        assertTrue(ResourceOverlay.snapshot(manifest, Set.of(), Set.of(), ignored -> false).isEmpty());
    }

    @Test
    void onlyTheTemporaryLayerMayBeSkippedWhenResolvingTheNextVisibleResource() {
        assertEquals("base", ResourceOverlay.top(List.of("base", "old"), "old"::equals));
        assertEquals("user", ResourceOverlay.top(List.of("base", "user", "old"), "old"::equals));
        assertEquals("manual", ResourceOverlay.top(List.of("base", "manual"), "old"::equals));
        assertNull(ResourceOverlay.top(List.of("old"), "old"::equals));
    }

    @Test
    void sameManifestReappliesWhenItsSourceChanges() {
        var overlay = new ResourceOverlay();
        var keys = new java.util.HashSet<>(Set.of(KEY));
        assertTrue(overlay.replaceBaseHits(keys));
        keys.clear();
        assertTrue(overlay.fromBase(KEY));
        assertFalse(overlay.replaceBaseHits(Set.of(KEY)));
        assertTrue(overlay.replaceBaseHits(Set.of()));
        assertFalse(overlay.fromBase(KEY));
    }

    @Test
    void serverPermissionManualRemovalAndDisconnectAffectOnlyTheOverlay() throws IOException {
        write(DEFAULT + "/" + KEY, "base");
        var pack = LocalPackFiles.find(game);
        var overlay = new ResourceOverlay();
        overlay.select(false, false, () -> fail("not enabled"));
        assertFalse(overlay.temporary());
        overlay.select(true, true, () -> fail("already selected by user"));
        assertFalse(overlay.release(true, () -> fail("saved selection"), () -> false));
        overlay.select(true, false, () -> true);
        assertTrue(overlay.temporary());
        assertTrue(overlay.release(false, () -> true, () -> false));
        overlay.select(true, false, () -> true);
        overlay.select(true, false, () -> fail("manually removed"));
        assertTrue(overlay.removed());
        overlay.disconnect();
        assertFalse(overlay.removed());
        overlay.select(true, false, () -> true);
        assertTrue(overlay.temporary());
        assertFalse(overlay.release(true, () -> fail("user saved this pack"), () -> false));
        try (var input = pack.open(KEY)) {
            assertTrue(ResourceOverlay.matches(input, descriptor("base")));
        }
    }
}
