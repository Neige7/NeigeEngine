package pers.neige.engine.data;

import java.util.List;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ComponentTemplatesTest {
    @Test
    void localTemplateTakesPrecedenceAndCanNestSharedOnes() {
        val shared = new MemoryConfiguration();
        shared.set("title.root.text", "<prop::label>");
        shared.set("panel.root.type", "button");
        val local = new MemoryConfiguration();
        local.set("panel.root.type", "canvas");
        local.set("panel.root.relative-parts.label.template", "title");
        local.set("panel.root.relative-parts.label.props.label", "<prop::value>");
        val instance = new MemoryConfiguration();
        instance.set("template", "panel");
        instance.set("props.value", "first");
        val templates = new ComponentTemplates(local, shared);
        val panel = templates.enter(instance);
        assertEquals("canvas", panel.getString("type"));
        val title = panel.getConfigurationSection("relative-parts.label");
        assertNotNull(title);
        assertEquals("first", templates.enter(title).getString("text"));
        assertEquals("<prop::label>", shared.getString("title.root.text"));
        assertEquals("button", new ComponentTemplates(null, shared).enter(instance).getString("type"));
    }

    @Test
    void keepsTypesAndIndependentNestedActions() {
        val library = new MemoryConfiguration();
        library.set("card.props.width", 72);
        library.set("card.props.caption", "default");
        library.set("card.root.type", "canvas");
        library.set("card.root.width", "<prop::width>");
        library.set("card.root.relative-parts.title.text", "<prop::caption>");
        library.set("card.root.actions.client.click", List.of("<prop::command>"));
        val templates = new ComponentTemplates(library);
        val first = new MemoryConfiguration();
        first.set("template", "card");
        first.set("props.command", "client-record: first");
        val one = templates.enter(first);
        templates.leave(first);
        val second = new MemoryConfiguration();
        second.set("template", "card");
        second.set("props.caption", "second");
        second.set("props.command", "client-record: second");
        second.set("width", 120);
        val two = templates.enter(second);
        templates.leave(second);
        assertEquals(72, one.getInt("width"));
        assertEquals(120, two.getInt("width"));
        assertEquals("default", one.getString("relative-parts.title.text"));
        assertEquals("second", two.getString("relative-parts.title.text"));
        assertEquals(List.of("client-record: first"), one.getStringList("actions.client.click"));
        assertEquals(List.of("client-record: second"), two.getStringList("actions.client.click"));
        assertFalse(two.contains("props"));
        assertEquals("<prop::caption>", library.getString("card.root.relative-parts.title.text"));
    }

    @Test
    void rejectsUnknownReferencesMissingPropertiesAndCycles() {
        val library = new MemoryConfiguration();
        val instance = new MemoryConfiguration();
        instance.set("template", "card");
        assertThrows(IllegalArgumentException.class, () -> new ComponentTemplates(null).enter(instance));
        library.set("card.root.text", "<prop::title>");
        assertThrows(IllegalArgumentException.class, () -> new ComponentTemplates(library).enter(instance));
        library.set("card.props.title", "card");
        library.set("card.root.relative-parts.sub.template", "card");
        val templates = new ComponentTemplates(library);
        val child = templates.enter(instance).getConfigurationSection("relative-parts.sub");
        assertNotNull(child);
        assertThrows(IllegalArgumentException.class, () -> templates.enter(child));
    }
}
