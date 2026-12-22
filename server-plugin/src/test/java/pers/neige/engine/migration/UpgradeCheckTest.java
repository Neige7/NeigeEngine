package pers.neige.engine.migration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class UpgradeCheckTest {
    private final @NonNull Logger logger = Logger.getAnonymousLogger();
    private final @NonNull List<LogRecord> messages = new ArrayList<>();

    UpgradeCheckTest() {
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(@NonNull LogRecord record) { messages.add(record); }
            @Override public void flush() {}
            @Override public void close() {}
        });
    }

    private static @NonNull Path directory(@NonNull Path root, int number) {
        return root.resolve("迁移指导" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "_" + number);
    }

    @Test
    void freshInstallWaitsForSuccessfulStartupAndRestartIsSilent(@TempDir @NonNull Path root) throws IOException {
        val marker = root.resolve("version.txt");
        val notice = UpgradeCheck.prepare(root, "1.0.0", logger);
        Files.writeString(root.resolve("config.yml"), "prefix: neigeengine");
        assertFalse(Files.exists(marker));
        assertTrue(messages.isEmpty());
        notice.run();
        assertEquals("1.0.0", Files.readString(marker).strip());
        UpgradeCheck.prepare(root, "1.0.0", logger).run();
        assertTrue(messages.isEmpty());
        assertFalse(Files.exists(directory(root, 1)));
    }

    @Test
    void modelAnimationOnlyNeedsAnUpdateNotice(@TempDir @NonNull Path root) throws IOException {
        val marker = Files.writeString(root.resolve("version.txt"), "1.1.0");
        val config = Files.writeString(Files.createDirectories(root.resolve("models")).resolve("example.yml"), "custom: {}");
        val notice = UpgradeCheck.prepare(root, "1.2.0", logger);
        assertTrue(messages.isEmpty());
        notice.run();
        assertTrue(messages.stream().anyMatch(log -> log.getLevel() == Level.INFO &&
            log.getMessage().contains("骨骼蒙皮") && log.getMessage().contains("无需手动迁移")));
        assertEquals("1.2.0", Files.readString(marker).strip());
        assertEquals("custom: {}", Files.readString(config));
        assertFalse(Files.exists(directory(root, 1)));
    }

    @Test
    void existingInstallationOnlyGetsReleaseSummary(@TempDir @NonNull Path root) throws IOException {
        val config = Files.writeString(root.resolve("config.yml"), "prefix: sample");
        UpgradeCheck.prepare(root, "1.0.0", logger).run();
        assertTrue(messages.stream().anyMatch(log -> log.getLevel() == Level.INFO &&
            log.getMessage().contains("首次公开发行")));
        assertEquals("prefix: sample", Files.readString(config));
        assertFalse(Files.exists(directory(root, 1)));
    }

    @Test
    void nestedSectionsAndInvalidConfiguration(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectories(root.resolve("nested")).resolve("settings.yml");
        assertFalse(MigrationGuide.matches(root, "feature"));
        Files.writeString(file, "other: true");
        assertTrue(MigrationGuide.matches(root, null));
        assertFalse(MigrationGuide.matches(root, "feature"));
        Files.writeString(file, "feature:\n  enabled: true");
        assertTrue(MigrationGuide.matches(root, "feature"));
        Files.writeString(file, "feature: [unclosed-input");
        val error = assertThrows(IOException.class, () -> MigrationGuide.matches(root, "feature"));
        assertFalse(String.valueOf(error.getMessage()).contains("unclosed-input"));
    }

    @Test
    void exportProtectsExistingDirectoriesAndFiles(@TempDir @NonNull Path root) throws IOException {
        Files.createDirectory(directory(root, 1));
        Files.writeString(directory(root, 2), "keep");
        val first = new MigrationGuide(MigrationGuide.parse("1.0.1"), "核对菜单", Level.WARNING, "需要核对", "菜单说明");
        val second = new MigrationGuide(MigrationGuide.parse("1.0.2"), "核对物品", Level.SEVERE, "重大变更", "物品说明");
        UpgradeCheck.report(root, "1.0.0 → 1.0.2", List.of(first, second), logger);
        val folder = directory(root, 3);
        val readme = Files.readString(folder.resolve("README.md"));
        assertEquals("keep", Files.readString(directory(root, 2)));
        assertEquals("菜单说明", Files.readString(folder.resolve("1.0.1.md")));
        assertEquals("物品说明", Files.readString(folder.resolve("1.0.2.md")));
        assertTrue(readme.contains("(1.0.1.md)") && readme.indexOf("1.0.1.md") < readme.indexOf("1.0.2.md"));
        assertTrue(messages.stream().anyMatch(log -> log.getLevel() == Level.SEVERE));
    }

    @Test
    void noNotesBetweenNumericPatchVersions(@TempDir @NonNull Path root) throws IOException {
        val marker = Files.writeString(root.resolve("version.txt"), "1.0.9");
        UpgradeCheck.prepare(root, "1.0.10", logger).run();
        assertEquals(1, messages.size());
        assertEquals(Level.INFO, messages.getFirst().getLevel());
        assertTrue(messages.getFirst().getMessage().contains("无迁移注意事项"));
        assertEquals("1.0.10", Files.readString(marker).strip());
        assertFalse(Files.exists(directory(root, 1)));
    }

    @Test
    void downgradeAndBrokenMarkerDoNotReplaceHistory(@TempDir @NonNull Path root) throws IOException {
        for (val value : List.of("2.0.0", "bad", "")) {
            val marker = Files.writeString(root.resolve("version.txt"), value);
            messages.clear();
            UpgradeCheck.prepare(root, "1.0.0", logger).run();
            assertEquals(value, Files.readString(marker));
            assertEquals(1, messages.size());
            assertTrue(messages.getFirst().getLevel().intValue() >= Level.WARNING.intValue());
            assertFalse(Files.exists(directory(root, 1)));
        }
    }

    @Test
    void changedMarkerBetweenCheckAndStartupIsPreserved(@TempDir @NonNull Path root) throws IOException {
        val marker = Files.writeString(root.resolve("version.txt"), "1.0.0");
        val notice = UpgradeCheck.prepare(root, "1.1.0", logger);
        Files.writeString(marker, "1.2.0");
        notice.run();
        assertEquals("1.2.0", Files.readString(marker));
        assertFalse(Files.exists(directory(root, 1)));
        assertEquals(Level.WARNING, messages.getFirst().getLevel());
    }
}
