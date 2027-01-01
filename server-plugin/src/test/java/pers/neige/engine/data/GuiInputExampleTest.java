package pers.neige.engine.data;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.gui.GuiInputData;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class GuiInputExampleTest {
    @Test
    void formOnlyShipsWhenCreatingTheGuiFolder(@TempDir @NonNull Path root) throws IOException {
        install(root);
        assertEquals("input-form", ConfigFolder.gui(root.resolve("gui/input-form.yml")).getString("id"));
        val existing = root.resolve("existing");
        Files.createDirectories(existing.resolve("gui"));
        install(existing);
        assertFalse(Files.exists(existing.resolve("gui/input-form.yml")));
        assertTrue(Files.exists(existing.resolve("gui/agent-test.yml")));
        for (val name : List.of("input-form.yaml", "custom.yml")) {
            val server = root.resolve(name);
            val folder = Files.createDirectories(server.resolve("gui"));
            val custom = Files.writeString(folder.resolve(name), "id: input-form\ntitle: 自定义\n");
            install(server);
            assertFalse(Files.exists(folder.resolve("input-form.yml")));
            assertEquals("自定义", ConfigFolder.gui(custom).getString("title"));
        }
    }

    private void install(@NonNull Path root) {
        ConfigFolder.installGuiExamples(root, name -> {
            try (val resource = getClass().getResourceAsStream("/" + name)) {
                assertNotNull(resource);
                Files.createDirectories(root.resolve(name).getParent());
                Files.copy(resource, root.resolve(name));
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        });
    }

    @Test
    void editorStylesKeepExistingYamlSparseAndUnwrapNestedActions() throws Exception {
        val yaml = new YamlConfiguration();
        yaml.loadFromString("""
            title: {type: input}
            body: {type: textarea, max-length: 1024}
            draft:
              type: textbox
              bordered: false
              text-color: '#334455'
              placeholder: 输入标题
              placeholder-offset: [2, 3]
              placeholder-color: 8421504
              trim-nonblank: true
              clear-on-submit: true
              submit-on-enter:
                unfocused: true
                condition: 'value.length > 0'
                actions:
                  type: post
                  channel: preview
                  input: {subject: '<gui::input_draft>'}
            """);
        assertTrue(GuiDefinition.inputValues("input", yaml.getConfigurationSection("title")).isEmpty());
        assertEquals(Map.of("max-length", 1024), GuiDefinition.inputValues("textarea", yaml.getConfigurationSection("body")));
        val fields = GuiDefinition.inputValues("textbox", yaml.getConfigurationSection("draft"));
        val draft = GuiInputData.readOptions("textbox", fields::get);
        assertFalse(draft.bordered());
        assertEquals("输入标题", draft.placeholder());
        assertEquals(0xFF808080, draft.placeholderColor());
        assertEquals(2, draft.offsetX());
        assertEquals(3, draft.offsetY());
        assertTrue(draft.trimNonblank() && draft.clearOnSubmit() && draft.submitOnEnter().unfocused());
        assertEquals(List.of(Map.of("type", "post", "channel", "preview", "input",
            Map.of("subject", "<gui::input_draft>"))), draft.submitOnEnter().actions());
    }

    @Test
    void bundledFormSubmitsDistinctEditorsAndChecksThemOnTheServer() throws Exception {
        val yaml = new YamlConfiguration();
        try (val stream = getClass().getResourceAsStream("/gui/input-form.yml")) {
            assertNotNull(stream);
            yaml.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        val components = yaml.getConfigurationSection("components");
        assertNotNull(components);
        for (val id : new String[]{"subject", "body"}) {
            val input = GuiInputData.read(components.getString(id + ".type"), components.get(id + ".max-length"));
            assertEquals("body".equals(id), input.multiline());
            assertEquals(input.multiline() ? 1024 : 40, input.maxLength());
        }
        val submit = components.getMapList("submit.actions.client.click").getFirst();
        assertEquals("post", submit.get("type"));
        assertEquals(Map.of("subject", "<gui::input_subject>", "body", "<component::body_value>"), submit.get("input"));
        val channel = "post." + submit.get("channel");
        assertFalse(yaml.getString(channel + ".condition", "").isBlank());
        assertFalse(yaml.getStringList(channel + ".deny").isEmpty());
    }
}
