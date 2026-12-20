package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.variable.ClientNodeSpec;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class ClientNodeCatalogTest {
    @Test void onlyEnabledDefinitionsSurviveTheWire(@TempDir @NonNull Path root) throws Exception {
        val category = ConfigFolder.CLIENT_NODES;
        category.install(root, Logger.getAnonymousLogger());
        assertTrue(ClientNodeCatalog.load(category.load(root)).values().isEmpty());
        val folder = root.resolve("client-nodes");
        val spec = Files.readString(folder.resolve("example.yml")).replace("necalc:", "towncalc:")
            .replace("enabled: false", "enabled: true");
        Files.writeString(Files.createDirectories(folder.resolve("town")).resolve("a.yaml"), spec);
        val data = NbtCodec.decode(NbtCodec.encode(ClientNodeCatalog.load(category.load(root))));
        assertEquals(List.of("towncalc"), List.copyOf(data.values().keySet()));
        val tree = ClientNodeSpec.compile("towncalc", data.getCompound("towncalc").toJava(), Object::toString);
        assertEquals(3, tree.parse("d_3").args().get("amount"));
        assertEquals("js: String(global.amount * 2)", tree.parse("double_3").value());
        assertTrue((ClientCapabilities.SUPPORTED & ClientCapabilities.CLIENT_NODES) != 0);
        Files.writeString(folder.resolve("b.yml"), spec);
        assertThrows(IOException.class, () -> category.load(root));
    }

    @Test void invalidTreesOrBuiltinNamesRejectTheWholeCatalog() throws Exception {
        for (val spec : List.of("gui: {value: x}", "client-player: {value: x}", "UPPER: {value: x}",
            "a: {enabled: 'false'}", "a: {value: x, server: ignored}", "a: {argument: {key: x, type: y, value: z}}",
            "a: {literals: [{key: op, value: x}, {key: op, value: y}]}", "a: {argument: {key: x, type: string}}")) {
            val yaml = new YamlConfiguration();
            yaml.loadFromString("valid: {value: good}\n" + spec);
            assertThrows(IOException.class, () -> ClientNodeCatalog.load(yaml), spec);
        }
    }
}
