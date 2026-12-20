package pers.neige.engine.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.resource.ResourceDescriptor;
import pers.neige.engine.common.resource.ResourceHash;
import pers.neige.engine.common.resource.ResourceManifest;
import pers.neige.engine.common.resource.ResourcePackage;

class ResourceWireTest {
    @Test
    void manifestAndBinaryContentRoundTrip() throws Exception {
        byte[] bytes = "resource-content".getBytes(StandardCharsets.UTF_8);
        ResourceDescriptor resource = new ResourceDescriptor("assets/neigeengine/test.txt",
            ResourceHash.sha256(bytes), bytes.length, "test-pack", "assets/neigeengine");
        ResourceManifest manifest = new ResourceManifest(List.of(resource),
            List.of(new ResourcePackage("test-pack", "assets/neigeengine", "package-hash", bytes.length, 1)));
        NbtCompound packet = manifest.toNbt().putByteArray("content", bytes);
        NbtCompound decoded = NbtCodec.decode(NbtCodec.encode(packet));
        ResourceManifest decodedManifest = ResourceManifest.fromNbt(decoded);
        assertEquals(resource, decodedManifest.resources().get(0));
        assertEquals("test-pack", decodedManifest.packages().get(0).id());
        assertArrayEquals(bytes, decoded.getByteArray("content"));
    }

    @Test
    void packageHashIsOrderIndependent() {
        ResourceDescriptor first = new ResourceDescriptor("b.txt", "hash-b", 2, "pack", "");
        ResourceDescriptor second = new ResourceDescriptor("a.txt", "hash-a", 2, "pack", "");
        assertEquals(ResourceHash.packageHash(List.of(first, second)),
            ResourceHash.packageHash(List.of(second, first)));
    }
}
