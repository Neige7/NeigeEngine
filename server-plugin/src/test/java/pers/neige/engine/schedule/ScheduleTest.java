package pers.neige.engine.schedule;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class ScheduleTest {
    private final @NonNull MemoryConfiguration config = new MemoryConfiguration();

    @Test
    void shippedClocksAreValidAndDisabled(@TempDir @NonNull Path directory) throws IOException {
        ConfigFolder.SCHEDULERS.install(directory, Logger.getAnonymousLogger());
        val examples = ConfigFolder.SCHEDULERS.load(directory);
        assertEquals(3, examples.getKeys(false).size());
        for (val id : examples.getKeys(false)) {
            val entry = examples.getConfigurationSection(id);
            assertFalse(entry.getBoolean("enabled", true));
            assertNotNull(Schedule.parse(entry));
        }
    }

    @Test
    void relativeTimerRunsOncePerTickAtMostAndResetsOnReload() throws IOException {
        config.set("type", "timer");
        config.set("delay", 0);
        config.set("repeat", 2);
        val timer = Schedule.parse(config);
        assertEquals(3000, timer.next(3000, 0));
        assertEquals(4900, timer.next(3900, 1));
        assertEquals(Long.MAX_VALUE, timer.next(8000, 2));
        assertEquals(8000, timer.next(8000, 0));
    }

    @Test
    void fixedTimeSkipsMissedSlotsAndNeverWraps() throws IOException {
        config.set("type", "timer");
        config.set("start-time", 1000L);
        config.set("interval", 150);
        config.set("repeat", 4);
        val timer = Schedule.parse(config);
        assertEquals(1000, timer.next(999, 0));
        assertEquals(1150, timer.next(1000, 0));
        assertEquals(1450, timer.next(1302, 0));
        assertEquals(1450, timer.next(1302, 2));
        assertEquals(Long.MAX_VALUE, timer.next(1450, 0));
        config.set("repeat", -1);
        config.set("interval", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, Schedule.parse(config).next(1100, 0));
    }

    @Test
    void cronHonorsZoneYearAndExclusiveBoundary() throws IOException {
        config.set("type", "cron");
        config.set("time-zone", "Asia/Shanghai");
        long five = Instant.parse("2026-12-18T21:00:00Z").toEpochMilli();
        config.set("expression", "0 0 5 * * ?");
        val daily = Schedule.parse(config);
        assertEquals(five, daily.next(five - 1, 0));
        assertEquals(five + 86_400_000, daily.next(five, 0));
        config.set("expression", "0 0 5 19 12 ? 2026");
        val once = Schedule.parse(config);
        assertEquals(five, once.next(five - 1, 0));
        assertEquals(Long.MAX_VALUE, once.next(five, 1));
        config.set("time-zone", "Invalid/City");
        assertThrows(IOException.class, () -> Schedule.parse(config));
        config.set("time-zone", "UTC");
        config.set("expression", "bad");
        assertThrows(IOException.class, () -> Schedule.parse(config));
    }

    @Test
    void rejectsConflictingAndMalformedTimerFields() {
        config.set("type", "timer");
        for (val key : List.of("interval", "repeat", "delay", "start-time")) {
            for (val value : List.of(-2, 1.5, "foo")) {
                config.set(key, value);
                assertThrows(IOException.class, () -> Schedule.parse(config));
            }
            config.set(key, null);
        }
        config.set("start-time", 0);
        config.set("delay", 1);
        assertThrows(IOException.class, () -> Schedule.parse(config));
    }
}
