package pers.neige.engine.region;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.schedule.ScheduleManager;
import static org.junit.jupiter.api.Assertions.*;

class RegionIndexTest {
    private final @NonNull MemoryConfiguration source = new MemoryConfiguration();
    private final @NonNull AtomicInteger compiled = new AtomicInteger();

    private void add(@NonNull String id, int priority, int start, int end) {
        val node = source.createSection(id);
        node.set("world", "world");
        node.set("priority", priority);
        node.set("from", List.of(start, 80, start));
        node.set("to", List.of(end, 60, end));
        node.set("actions.enter", "tell: hello");
        node.set("actions.leave", "tell: bye");
    }

    private @NonNull RegionIndex index() throws IOException {
        return RegionIndex.load(source, raw -> {
            compiled.incrementAndGet();
            return null;
        }, raw -> null, new ScheduleManager.Batch());
    }

    @Test
    void negativeBlocksInclusiveReversedCornersAndWorldFilter() throws IOException {
        add("gate", -1, -15, -17);
        val index = index();
        assertEquals("gate", index.find("world", -17, 60, -15).id());
        assertEquals("gate", index.find("world", -15, 80, -17).id());
        assertNull(index.find("world", -16, 59, -16));
        assertNull(index.find("world", -16, 81, -16));
        assertNull(index.find("world", -18, 60, -15));
        assertNull(index.find("world", -16, 70, -14));
        assertNull(index.find("World", -16, 70, -16));
        assertEquals(2, compiled.get());
    }

    @Test
    void competingGridSizesRespectOrderPriorityAndExtremeCoordinates() throws IOException {
        add("outer", 2, -30_000_000, 30_000_000);
        add("tie", 2, -1, 1);
        add("inner", 3, 0, 0);
        add("disabled", 4, 0, 0);
        source.set("disabled.enabled", false);
        val index = index();
        assertEquals("inner", index.find("world", 0, 66, 0).id());
        for (int x : List.of(-30_000_000, -1, 1, 30_000_000)) {
            assertEquals("outer", index.find("world", x, 66, x).id());
        }
        assertEquals(6, compiled.get());
    }

    @Test
    void rejectsMalformedDefinitionsWithoutChangingOldSnapshot() throws IOException {
        add("zone", 1, 0, 1);
        val old = index();
        for (val invalid : List.of(List.of(1, 2), List.of(0, 1.5, 2), List.of(0, 0, Integer.MIN_VALUE))) {
            source.set("zone.to", invalid);
            assertThrows(IOException.class, this::index);
        }
        source.set("zone.to", List.of(0, 1, 2));
        source.set("zone.actions", null);
        val passive = index();
        assertEquals(List.of("zone"), passive.ids());
        assertThrows(UnsupportedOperationException.class, () -> passive.ids().clear());
        assertNull(passive.find("world", Double.NaN, 60, 1));
        assertFalse(passive.contains("zone", "world", 0, Double.NaN, 1));
        assertFalse(passive.contains("zone", "other", 0, 1, 2));
        assertTrue(passive.contains("zone", "world", 0, 1, 2));
        assertNull(passive.find("world", 0, 1, 2).enter().action());
        source.set("zone.enter-condition", "true");
        assertThrows(IOException.class, this::index);
        assertEquals("zone", old.find("world", 1, 60, 1).id());
    }

    @Test
    void sphereAndCylindersUseSubBlockPositionsAndInclusiveHeight() throws IOException {
        val node = source.createSection("round");
        node.set("world", "world");
        node.set("type", "sphere");
        node.set("center.x", -0.5);
        node.set("center.y", 1.5);
        node.set("center.z", 0.5);
        node.set("radius", 0.25);
        node.set("enter-actions", "tell: hello");
        val sphere = index();
        assertTrue(sphere.precise("world"));
        assertNotNull(sphere.find("world", -0.25, 1.5, 0.5));
        assertNull(sphere.find("world", -0.24, 1.5, 0.5));
        assertNull(sphere.find("world", -0.5, 1.76, 0.5));
        node.set("type", "cylinder");
        node.set("min-y", -2);
        node.set("max-y", 3);
        val tower = index();
        assertNotNull(tower.find("world", -0.5, 3.99, 0.5));
        assertNull(tower.find("world", -0.5, -2.01, 0.5));
        node.set("type", "infinite-cylinder");
        assertNotNull(index().find("world", -0.5, -200, 0.5));
        for (val bad : List.of(0, -1, Double.NaN, Double.POSITIVE_INFINITY)) {
            node.set("radius", bad);
            assertThrows(IOException.class, this::index);
        }
    }

    @Test
    void namedCornersAndTaskValidation() throws IOException {
        val node = source.createSection("box");
        node.set("world", "world");
        node.set("type", "xz-rect");
        node.set("point-a.x", 15);
        node.set("point-a.z", 1);
        node.set("point-b.x", 16);
        node.set("point-b.z", -1);
        node.set("tasks.pulse.actions", "tell: hello");
        val plane = index();
        assertNotNull(plane.find("world", 16.99, 123, 1.4));
        assertNull(plane.find("world", 17, 123, 1));
        node.set("type", "aabb");
        assertThrows(IOException.class, this::index);
        node.set("point-a.y", 50);
        node.set("point-b.y", 52);
        assertNull(index().find("world", 16, 123, 1));
        node.set("tasks.pulse.period", -1);
        assertThrows(IOException.class, this::index);
        node.set("tasks.pulse.period", null);
        node.set("tasks.pulse.scheduler", "missing");
        assertThrows(IOException.class, this::index);
    }

    @Test
    void conditionsCompileOncePerTaskAndSkippedOccurrencesAdvanceTheSameClock() throws IOException {
        add("gate", 1, 0, 1);
        source.set("gate.tasks.loop.actions", "tell: pulse");
        source.set("gate.tasks.loop.condition", "perm('gate')");
        source.set("gate.tasks.loop.period", 4);
        source.set("gate.tasks.once.actions", "tell: once");
        val current = RegionIndex.load(source, raw -> null, script -> {
            assertEquals("perm('gate')", script);
            compiled.incrementAndGet();
            return null;
        }, new ScheduleManager.Batch());
        val tasks = current.find("world", 0, 70, 0).tasks();
        assertEquals(1, compiled.get());
        assertEquals(8, tasks.getFirst().nextDue(4));
        assertEquals(Long.MAX_VALUE, tasks.getLast().nextDue(4));
        assertEquals(12, new RegionIndex.Task("pulse", 0, 0, "clock", null, null).nextDue(11));
        assertThrows(IllegalArgumentException.class, () -> RegionIndex.load(source, raw -> null,
            script -> { throw new IllegalArgumentException("invalid"); }, new ScheduleManager.Batch()));
        assertEquals(2, current.find("world", 0, 70, 0).tasks().size());
    }

    @Test
    void emptyTaskConditionCannotBeLostDuringBukkitConversion(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("sample.yml");
        for (val invalid : List.of("null", "''", "'   '", "true", "[]")) {
            Files.writeString(file, "zone: {tasks: {pulse: {actions: test, condition: " + invalid + "}}}\n");
            val error = assertThrows(IOException.class, () -> ConfigFolder.REGIONS.loadDirectory(root));
            assertTrue(error.getMessage().contains("zone.tasks.pulse"));
        }
        Files.writeString(file, "zone: {tasks: {pulse: {actions: test, condition: 'false'}}}\n");
        assertEquals("false", ConfigFolder.REGIONS.loadDirectory(root).getString("zone.tasks.pulse.condition"));
    }

    @Test
    void legacyAndNamedCornersAgreeAndDuplicateFieldsFail() throws IOException {
        add("gate", 1, -15, -17);
        val old = index().find("world", -16, 60, -16);
        val node = source.getConfigurationSection("gate");
        node.set("type", "aabb");
        node.set("point-a.x", -15);
        node.set("point-a.y", 80);
        node.set("point-a.z", -15);
        node.set("point-b.x", -17);
        node.set("point-b.y", 60);
        node.set("point-b.z", -17);
        assertThrows(IOException.class, this::index);
        node.set("from", null);
        node.set("to", null);
        node.set("enter-actions", node.get("actions.enter"));
        assertThrows(IOException.class, this::index);
        node.set("actions.enter", null);
        node.set("leave-actions", node.get("actions.leave"));
        assertThrows(IOException.class, this::index);
        node.set("actions.leave", null);
        assertEquals(old.shape(), index().find("world", -16, 60, -16).shape());
    }

    @Test
    void examplesAreInertAndUseAllFiveShapes(@TempDir @NonNull Path root) throws IOException {
        ConfigFolder.REGIONS.install(root, Logger.getAnonymousLogger());
        val examples = ConfigFolder.REGIONS.load(root);
        assertTrue(RegionIndex.load(examples, raw -> fail("disabled"),
            raw -> fail("disabled"), new ScheduleManager.Batch()).empty());
        assertEquals(Set.of("spawn", "arena", "spring", "tower", "training"), examples.getKeys(false));
        for (val id : examples.getKeys(false)) {
            val node = examples.getConfigurationSection(id);
            assertTrue(node.contains("enter-actions") && node.contains("leave-actions"), id);
            // The training ground additionally requires the optional pulse clock.
            if (!id.equals("training")) node.set("enabled", true);
        }
        val index = RegionIndex.load(examples, raw -> null, raw -> null, new ScheduleManager.Batch());
        assertEquals("spawn", index.find("world", 12.99, 80.99, 12.99).id());
        assertNull(index.find("world", 13, 80, 12));
        assertEquals("arena", index.find("world", 200, -64, 400.99).id());
        assertNull(index.find("world", 200, -64, 401));
        val spring = index.find("world", -30.5, 76, 0.5);
        assertEquals("spring", spring.id());
        assertEquals(40, spring.tasks().getFirst().delay());
        assertEquals(20, spring.tasks().getFirst().period());
        assertNull(index.find("world", -30.5, 76.01, 0.5));
        assertEquals("tower", index.find("world", 110, 140.99, 100).id());
        assertNull(index.find("world", 110, 141, 100));
        val training = RegionShape.parse(examples.getConfigurationSection("training"));
        assertTrue(training.contains(26.5, 250, 0.5));
        assertFalse(training.contains(26.51, 250, 0.5));
        examples.set("training.enabled", true);
        assertThrows(IOException.class, () -> RegionIndex.load(examples, raw -> null, raw -> null, new ScheduleManager.Batch()));
    }
}
