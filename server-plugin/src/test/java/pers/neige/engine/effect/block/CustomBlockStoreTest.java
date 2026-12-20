package pers.neige.engine.effect.block;

import java.util.UUID;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.craftbukkit.persistence.DirtyCraftPersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.block.CustomBlockStore.Cell;
import pers.neige.engine.effect.block.CustomBlockStore.InvalidEntryException;

import static org.junit.jupiter.api.Assertions.*;

final class CustomBlockStoreTest {
    @Test
    void chunkTagRoundTripKeepsLocalCoordinatesSignedHeightAndUnknownDefinitions() {
        val chunk = new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
        val key = CustomBlockStore.key(-1, -64, -17);
        assertEquals("neigeengine:custom-block/15/-64/15", key.toString());
        assertEquals(key, CustomBlockStore.key(15, -64, 15));
        val cell = new Cell(chunk, key);
        assertFalse(cell.marked());
        assertNull(cell.read());
        assertNull(cell.put(Material.DIRT, "ore"));
        assertFalse(chunk.dirty());
        val ore = cell.put(Material.STONE, "旧矿石.1|rare");
        assertNotNull(ore);
        assertEquals(Material.STONE, ore.material());
        assertTrue(chunk.dirty());
        assertNull(new Cell(chunk, CustomBlockStore.key(-1, 64, -17)).read());
        assertNull(new Cell(chunk, CustomBlockStore.key(-2, -64, -17)).read());
        assertNull(new Cell(chunk, CustomBlockStore.key(-1, -64, -16)).read());

        val other = new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
        assertNull(new Cell(other, key).read());
        other.putAll(chunk.toTagCompound());
        other.dirty(false);
        val restored = new Cell(other, key);
        assertTrue(restored.marked());
        assertEquals(ore, restored.read());
        assertNull(restored.put(Material.STONE, "new"));
        assertFalse(other.dirty());
        assertTrue(restored.remove(ore));
        assertTrue(other.dirty());
        assertFalse(restored.marked());
        assertNull(restored.read());
        assertEquals(ore, cell.read());
    }

    @Test
    void delayedRemovalCannotClearAReplacementWithTheSameDefinition() {
        val chunk = new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
        val cell = new Cell(chunk, CustomBlockStore.key(16, 0, 16));
        val old = cell.put(Material.STONE, "ore");
        assertTrue(cell.remove(old));
        val replacement = cell.put(Material.STONE, "ore");
        assertNotEquals(old.instanceId(), replacement.instanceId());
        chunk.dirty(false);
        assertFalse(cell.remove(old));
        assertEquals(replacement, cell.read());
        assertFalse(chunk.dirty());
    }

    @Test
    void wrongTypeMalformedAndFutureValuesFailClosedWithoutOverwritingTheChunk() {
        val chunk = new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
        val key = CustomBlockStore.key(0, 250, 0);
        val cell = new Cell(chunk, key);
        assertThrows(IllegalArgumentException.class, () -> cell.put(Material.STONE, " "));
        val expected = cell.put(Material.STONE, "ore");
        val id = UUID.randomUUID().toString();
        for (val raw : new String[]{"", "1|STONE", "2|STONE|" + id + "|ore", "1|DIRT|" + id + "|ore",
                "1|STONE|1-1-1-1-1|ore", "1|STONE|not-an-id|ore", "1|STONE|" + id + "|",
                "1|STONE|" + id + "| invalid", "1|STONE|" + id + "|" + "a".repeat(129)}) {
            chunk.set(key, PersistentDataType.STRING, raw);
            chunk.dirty(false);
            assertTrue(cell.marked());
            assertThrows(InvalidEntryException.class, cell::read);
            assertThrows(InvalidEntryException.class, () -> cell.put(Material.STONE, "new"));
            assertThrows(InvalidEntryException.class, () -> cell.remove(expected));
            assertEquals(raw, chunk.get(key, PersistentDataType.STRING));
            assertFalse(chunk.dirty());
        }
        chunk.set(key, PersistentDataType.INTEGER, 42);
        chunk.dirty(false);
        assertTrue(cell.marked());
        assertThrows(InvalidEntryException.class, cell::read);
        assertThrows(InvalidEntryException.class, () -> cell.put(Material.STONE, "new"));
        assertThrows(InvalidEntryException.class, () -> cell.remove(expected));
        assertEquals(42, chunk.get(key, PersistentDataType.INTEGER));
        assertFalse(chunk.dirty());
    }
}
