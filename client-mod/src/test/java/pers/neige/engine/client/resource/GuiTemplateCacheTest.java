package pers.neige.engine.client.resource;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.resource.ResourceHash;

class GuiTemplateCacheTest {
    @Test
    void onlyStaticFieldsSurviveReconnect(@TempDir @NonNull Path directory) throws IOException {
        val bytes = NbtCodec.encode(new NbtCompound().putString("id", "main").putInt("width", 400));
        val hash = ResourceHash.sha256(bytes);
        val offered = NbtList.fromIterable(List.of(hash));
        val cache = new GuiTemplateCache(directory);
        assertFalse(cache.available(offered).contains(hash));
        val request = new NbtCompound().putString("id", "alias").putString("definition-hash", hash);
        assertThrows(IOException.class, () -> cache.open(request));
        val item = new GuiSlotData("main-hand", "minecraft:diamond", 3);
        val first = cache.open(request.putByteArray("definition", bytes).putString("session", "first")
            .putCompound("variables", new NbtCompound().putString("status", "old"))
            .putCompound("slots", new NbtCompound().putCompound("slot", item.toNbt())));
        assertEquals("alias", first.id());
        assertEquals("main", first.title());
        assertEquals(item, first.slotStates().get("slot"));
        val next = new GuiTemplateCache(directory);
        assertTrue(next.available(offered).contains(hash));
        val reopened = next.open(new NbtCompound().putString("id", "main").putString("definition-hash", hash)
            .putString("session", "second").putCompound("variables", new NbtCompound().putString("n", "new")));
        assertEquals(400, reopened.width());
        assertEquals("second", reopened.sessionId());
        assertEquals(Map.of("n", "new"), reopened.variables());
        assertTrue(reopened.slotStates().isEmpty());
    }

    @Test
    void corruptOrChangedDefinitionsAreNeverConfirmed(@TempDir @NonNull Path directory) throws IOException {
        val bytes = NbtCodec.encode(new NbtCompound().putString("id", "main").putInt("width", 401));
        val hash = ResourceHash.sha256(bytes);
        val older = NbtCodec.encode(new NbtCompound().putString("id", "main").putInt("width", 400));
        val cache = new GuiTemplateCache(directory);
        val request = new NbtCompound().putString("id", "main").putString("definition-hash", hash);
        Files.write(directory.resolve(hash + ".nbt"), older);
        assertFalse(cache.available(NbtList.fromIterable(List.of(hash))).contains(hash));
        assertThrows(IOException.class, () -> cache.open(request.putByteArray("definition", older)));
        assertEquals(401, cache.open(request.putByteArray("definition", bytes)).width());
        val invalid = NbtCodec.encode(new NbtCompound().putString("session", "never-cache"));
        assertThrows(IOException.class, () -> cache.open(new NbtCompound()
            .putString("definition-hash", ResourceHash.sha256(invalid)).putByteArray("definition", invalid)));
    }
}
