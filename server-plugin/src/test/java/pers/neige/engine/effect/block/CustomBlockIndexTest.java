package pers.neige.engine.effect.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.craftbukkit.persistence.DirtyCraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.block.CustomBlockIndex.Key;
import pers.neige.engine.effect.block.CustomBlockStore.Cell;
import pers.neige.engine.effect.block.CustomBlockStore.Placement;

import static org.junit.jupiter.api.Assertions.*;

final class CustomBlockIndexTest {
    private final @NonNull List<Key> warnings = new ArrayList<>();
    private final @NonNull CustomBlockIndex index = new CustomBlockIndex(warnings::add);
    private final @NonNull Key chunk = new Key(UUID.randomUUID(), -2, 3);
    private final @NonNull DirtyCraftPersistentDataContainer data =
        new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());

    private @NonNull List<Placement> snapshot(@NonNull Key key) {
        return index.snapshot(key, data, -64, 320);
    }

    @Test
    void onlyFirstReadOfALoadedChunkEnumeratesTheContainer() {
        class CountingContainer extends CraftPersistentDataContainer {
            int scans;

            CountingContainer() {
                super(new CraftPersistentDataTypeRegistry());
            }

            @Override
            public @NonNull Set<NamespacedKey> getKeys() {
                scans++;
                return super.getKeys();
            }
        }
        val counted = new CountingContainer();
        assertTrue(index.snapshot(chunk, counted, -64, 320).isEmpty());
        assertEquals(0, counted.scans);
        val cell = new Cell(counted, CustomBlockStore.key(-32, 0, 48));
        val first = cell.put(Material.STONE, "first");
        val batch = index.changed(chunk, -32, 0, 48, first);
        assertTrue(index.drain(chunk, batch));
        assertEquals(0, counted.scans);
        assertEquals(1, index.snapshot(chunk, counted, -64, 320).size());
        val second = new Cell(counted, CustomBlockStore.key(-31, 0, 48)).put(Material.STONE, "second");
        val next = index.changed(chunk, -31, 0, 48, second);
        assertTrue(index.drain(chunk, next));
        assertEquals(2, index.snapshot(chunk, counted, -64, 320).size());
        assertEquals(1, counted.scans);
        index.unload(chunk);
        assertEquals(2, index.snapshot(chunk, counted, -64, 320).size());
        assertEquals(2, counted.scans);
    }

    @Test
    void indexedCoordinatesAreAbsoluteOrderedAndImmutableWithoutWriting() {
        val last = new Cell(data, CustomBlockStore.key(-17, -64, 48)).put(Material.STONE, "unknown");
        val high = new Cell(data, CustomBlockStore.key(-32, 319, 48)).put(Material.STONE, "high");
        val east = new Cell(data, CustomBlockStore.key(-32, -64, 63)).put(Material.STONE, "east");
        val first = new Cell(data, CustomBlockStore.key(-32, -64, 48)).put(Material.STONE, "a.b|c");
        data.dirty(false);
        val all = snapshot(chunk);
        assertEquals(List.of(
            new Placement(-32, -64, 48, "a.b|c", first.instanceId()),
            new Placement(-32, -64, 63, "east", east.instanceId()),
            new Placement(-32, 319, 48, "high", high.instanceId()),
            new Placement(-17, -64, 48, "unknown", last.instanceId())), all);
        assertThrows(UnsupportedOperationException.class, all::clear);
        assertSame(all, snapshot(chunk));
        assertFalse(data.dirty());
    }

    @Test
    void malformedOrUnrelatedMarkersNeverHideTheGoodOneOrLoseProtection() {
        val source = CustomBlockStore.key(1, 0, 1);
        new Cell(data, source).put(Material.STONE, "good");
        val raw = data.get(source, PersistentDataType.STRING);
        for (val suffix : List.of("16/0/1", "01/0/1", "1/-0/1", "1/-65/1", "1/320/1", "1/1/16",
                "1/2/3/4", "1/3/", "1/999999999999/2", "1/2", "a/b/c")) {
            data.set(new NamespacedKey("neigeengine", "custom-block/" + suffix), PersistentDataType.STRING, raw);
        }
        data.set(new NamespacedKey("other", "custom-block/0/0/0"), PersistentDataType.STRING, raw);
        data.set(new NamespacedKey("neigeengine", "other/0/0/0"), PersistentDataType.STRING, raw);
        val bad = new Cell(data, CustomBlockStore.key(2, 0, 2));
        data.set(bad.key(), PersistentDataType.INTEGER, 1);
        data.set(CustomBlockStore.key(3, 0, 2), PersistentDataType.STRING, "future-format");
        data.dirty(false);
        assertEquals(List.of("good"), snapshot(chunk).stream().map(Placement::definitionId).toList());
        assertTrue(bad.marked());
        assertThrows(CustomBlockStore.InvalidEntryException.class, bad::read);
        assertFalse(data.dirty());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void unreadableContainerSuppressesOnlyThatPageAndWarnsOnceUntilUnload() {
        val original = new Cell(data, CustomBlockStore.key(-32, 0, 48));
        val old = original.put(Material.STONE, "old");
        data.put("Invalid Namespace:legacy", data.getRaw().get(original.key().toString()));
        data.dirty(false);
        assertTrue(snapshot(chunk).isEmpty());
        assertTrue(snapshot(chunk).isEmpty());
        assertEquals(old, original.read());
        assertFalse(data.dirty());
        val next = new Cell(data, CustomBlockStore.key(-31, 0, 48)).put(Material.STONE, "next");
        val batch = index.changed(chunk, -31, 0, 48, next);
        assertTrue(index.drain(chunk, batch));
        assertTrue(snapshot(chunk).isEmpty());
        assertEquals(List.of(chunk), warnings);
        assertNotNull(data.getRaw().remove("Invalid Namespace:legacy"));
        assertTrue(snapshot(chunk).isEmpty());
        index.unload(chunk);
        assertEquals(2, snapshot(chunk).size());
        assertEquals(List.of(chunk), warnings);
    }

    @Test
    void worldUnloadDropsAllItsPagesAndQueuedChangesBeforeSameUuidReopens() {
        val cell = new Cell(data, CustomBlockStore.key(-32, 0, 48));
        val old = cell.put(Material.STONE, "old");
        val neighbor = new Key(chunk.world(), 1, 1);
        val other = new Key(UUID.randomUUID(), -2, 3);
        snapshot(chunk);
        snapshot(neighbor);
        val retained = snapshot(other);
        val batch = index.changed(chunk, -32, 0, 48, old);
        val second = index.changed(neighbor, 16, 0, 16, old);
        val unaffected = index.changed(other, -32, 0, 48, old);
        index.unloadWorld(chunk.world());
        assertTrue(cell.remove(old));
        val replacement = cell.put(Material.STONE, "reopened");
        assertEquals(replacement.instanceId(), snapshot(chunk).getFirst().instanceId());
        assertEquals(replacement.instanceId(), snapshot(neighbor).getFirst().instanceId());
        assertEquals(retained, snapshot(other));
        val active = index.changed(chunk, -32, 0, 48, replacement);
        assertFalse(index.drain(chunk, batch));
        assertFalse(index.drain(neighbor, second));
        assertTrue(index.drain(other, unaffected));
        assertTrue(index.drain(chunk, active));
    }

    @Test
    void sameTickReplacementAndRollbackShareOneNotificationOfTheFinalState() {
        val cell = new Cell(data, CustomBlockStore.key(-20, 5, 51));
        val original = cell.put(Material.STONE, "ore");
        val before = snapshot(chunk);
        assertTrue(cell.remove(original));
        val batch = index.changed(chunk, -20, 5, 51, null);
        val replacement = cell.put(Material.STONE, "ore");
        assertNull(index.changed(chunk, -20, 5, 51, replacement));
        assertFalse(cell.remove(original));
        assertTrue(index.drain(chunk, batch));
        assertFalse(index.drain(chunk, batch));
        assertEquals(original.instanceId(), before.getFirst().instanceId());
        assertEquals(replacement.instanceId(), snapshot(chunk).getFirst().instanceId());
        val another = new Cell(data, CustomBlockStore.key(-19, 5, 51));
        val temporary = another.put(Material.STONE, "rollback");
        val next = index.changed(chunk, -19, 5, 51, temporary);
        assertTrue(another.remove(temporary));
        assertNull(index.changed(chunk, -19, 5, 51, null));
        assertTrue(index.drain(chunk, next));
        assertEquals(List.of(replacement.instanceId()), snapshot(chunk).stream().map(Placement::instanceId).toList());
    }

    @Test
    void lazyReadAndUnloadIsolateWorldsChunksAndPendingWork() {
        val cell = new Cell(data, CustomBlockStore.key(-32, 0, 48));
        val old = cell.put(Material.STONE, "old");
        val batch = index.changed(chunk, -32, 0, 48, old);
        new Cell(data, CustomBlockStore.key(-31, 1, 49)).put(Material.STONE, "preexisting");
        val all = snapshot(chunk);
        assertEquals(2, all.size());
        val otherWorld = new Key(UUID.randomUUID(), -2, 3);
        val neighbor = new Key(chunk.world(), -1, 3);
        val worldBatch = index.changed(otherWorld, -32, 0, 48, old);
        val neighborBatch = index.changed(neighbor, -16, 0, 48, old);
        index.unload(chunk);
        assertTrue(cell.remove(old));
        val replacement = cell.put(Material.STONE, "reloaded");
        val newBatch = index.changed(chunk, -32, 0, 48, replacement);
        assertFalse(index.drain(chunk, batch));
        assertTrue(index.drain(otherWorld, worldBatch));
        assertTrue(index.drain(neighbor, neighborBatch));
        assertTrue(index.drain(chunk, newBatch));
        assertEquals("reloaded", snapshot(chunk).getFirst().definitionId());
    }
}
