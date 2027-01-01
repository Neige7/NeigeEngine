package pers.neige.engine.data;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuiControlsTest {
    @Test void controlsAreOptionalAndFalseShadowIsExplicit() throws Exception {
        val yaml = new YamlConfiguration();
        val style = new LinkedHashMap<String, Object>();
        assertTrue(GuiDefinition.Controls.read(yaml).backdrop());
        assertEquals("", GuiDefinition.Controls.read(yaml).closeKey());
        GuiDefinition.labelStyle(yaml, style);
        assertTrue(style.isEmpty());
        yaml.loadFromString("""
            backdrop: false
            close-key: key.keyboard.e
            components:
              caption: {type: label, fit-width: true, max-width: 48, shadow: false}
              plain: {type: label, fit-width: false, max-width: 48, shadow: true}
            """);
        val options = GuiDefinition.Controls.read(yaml);
        assertFalse(options.backdrop());
        assertEquals("key.keyboard.e", options.closeKey());
        GuiDefinition.labelStyle(yaml.getConfigurationSection("components.caption"), style);
        assertEquals(Map.of("fit-width", true, "max-width", 48, "shadow", false), style);
        style.clear();
        GuiDefinition.labelStyle(yaml.getConfigurationSection("components.plain"), style);
        assertEquals(Map.of("shadow", true), style);
    }
}
