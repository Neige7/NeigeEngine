package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.ClientEventCommand;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class EventCatalogTest {
    @Test
    void installsDisabledExampleAndSendsOnlyApprovedFolderActions(@TempDir @NonNull Path root) throws IOException {
        Files.writeString(root.resolve("events.yml"), "old: {}");
        ConfigFolder.EVENTS.install(root, Logger.getAnonymousLogger());
        assertTrue(Files.exists(root.resolve("events/example.yml")));
        assertTrue(EventCatalog.load(ConfigFolder.EVENTS.load(root)).values().isEmpty());
        val extra = Files.createDirectory(root.resolve("events/group")).resolve("signal.yaml");
        Files.writeString(extra, "hint:\n  event: signal\n  source: alert\n  auto-subscribe: false\n"
            + "  actions: ['client-record: test', 'js: true']\n");
        val wire = NbtCodec.decode(NbtCodec.encode(EventCatalog.load(ConfigFolder.EVENTS.load(root))));
        assertEquals(1, wire.values().size());
        val hint = wire.getCompound("hint");
        assertEquals(2, hint.getList("actions").size());
        assertFalse(hint.getBoolean("auto-subscribe", true));
        Files.writeString(root.resolve("events/duplicate.yml"), "hint: {}");
        assertThrows(IOException.class, () -> ConfigFolder.EVENTS.load(root));
    }

    @Test
    void olderClientsKeepOnlyRulesThatDoNotRequireCleanup() throws IOException {
        val config = new MemoryConfiguration();
        for (val id : List.of("plain", "owned")) {
            val node = config.createSection(id);
            node.set("event", "signal");
            node.set("actions", "client-record: ok");
        }
        config.set("owned.unload-actions", List.of("client-record: done"));
        val entries = EventCatalog.load(config);
        val old = new ClientLink("ready", "1.0.0", 3, ClientCapabilities.EVENTS);
        val capable = new ClientLink("ready", "1.0.0", 3, ClientCapabilities.EVENTS | ClientCapabilities.EVENT_UNLOAD);
        assertEquals(536870912, ClientCapabilities.EVENT_UNLOAD);
        assertSame(entries, EventCatalog.forClient(entries, capable));
        assertTrue(EventCatalog.supports(entries, "owned", capable));
        assertFalse(EventCatalog.supports(entries, "owned", old));
        assertFalse(EventCatalog.supports(entries, "missing", capable));
        val filtered = EventCatalog.forClient(entries, old);
        assertEquals(java.util.Set.of("plain"), filtered.values().keySet());
        val wire = NbtCodec.decode(NbtCodec.encode(entries));
        assertEquals(1, wire.getCompound("owned").getList("unload-actions").size());
    }

    @Test
    void refusesUnknownTriggersInvalidTimingAndServerActions() {
        for (val invalid : List.of("event", "source", "auto-subscribe", "throttle-ticks", "delay-ticks",
            "debounce-ticks", "actions.server", "unload-actions", "unload-actions.server", "unload-actions.client", "server-script")) {
            val config = new MemoryConfiguration();
            val node = config.createSection("entry");
            node.set("event", "tick");
            node.set("actions", "client-record: ok");
            node.set(invalid, switch (invalid) {
                case "throttle-ticks" -> -1;
                case "delay-ticks" -> 1.5;
                case "debounce-ticks" -> 5;
                case "unload-actions" -> true;
                default -> "unexpected";
            });
            assertThrows(IOException.class, () -> EventCatalog.load(config), invalid);
        }
    }

    @Test
    void controlCarriesValuesAndCannotSupplyAnAction() {
        assertEquals("js: true", ClientEventCommand.parse("emit info js: true").value());
        assertNull(ClientEventCommand.parse("subscribe name another"));
        assertNull(ClientEventCommand.parse("script js: true"));
        assertNull(ClientEventCommand.parse("emit info " + "x".repeat(512)));
        assertEquals(ClientCapabilities.EVENTS, ClientCapabilities.SUPPORTED & ClientCapabilities.EVENTS);
    }
}
