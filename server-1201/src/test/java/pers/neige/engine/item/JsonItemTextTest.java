package pers.neige.engine.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonItemTextTest {
    @Test void unstyledFastPathCannotEatAnEscapeOrAnExtraField() {
        for (boolean plain : List.of(true, false)) {
            assertEquals("", JsonItemText.render("\"\"", plain));
            assertEquals("中文", JsonItemText.render("{\"text\":\"中文\"}", plain));
            assertEquals("a\"b", JsonItemText.render("{\"text\":\"a\\\"b\"}", plain));
            assertEquals("A\nB", JsonItemText.render("\"A\\nB\"", plain));
            assertEquals(plain ? "A" : "§aA", JsonItemText.render("{\"text\":\"A\",\"color\":\"green\"}", plain));
            assertNull(JsonItemText.render("\"A\"\"B\"", plain));
        }
    }

    @Test void styleCanFollowChildrenAndSiblingsRestoreTheirOwnParent() {
        String json = """
            {"extra":[{"text":"B","bold":false},{"text":"C","color":"#12abef"},"D"],
             "text":"A","color":"red","bold":true,"strikethrough":true,"italic":true,
             "obfuscated":true,"underlined":true,"hoverEvent":{"contents":{"text":"hidden"}}}
            """;
        assertEquals("§c§k§l§m§n§oA§c§k§m§n§oB§x§1§2§a§b§e§f§k§l§m§n§oC§c§k§l§m§n§oD", JsonItemText.render(json, false));
        assertEquals("ABCD", JsonItemText.render(json, true));
    }

    @Test void arrayUsesFirstStyleAndResetsWithoutAColor() {
        String json = """
            [{"text":"a","bold":true},{"text":"b","bold":false},{"text":"c","italic":true},"d",1,true]
            """;
        assertEquals("§la§rb§l§oc§r§ld1true", JsonItemText.render(json, false));
        assertEquals("abcd1true", JsonItemText.render(json, true));
    }

    @Test void translationArgumentsAndIgnoredEvents() {
        String json = """
            {"translate":"test.missing","fallback":"%2$s %% %1$s %s.","color":"gold",
             "with":[{"text":"X","color":"blue"},7],"clickEvent":{"value":"ignore"}}
            """;
        assertEquals("§67 % §9X§6 §9X§6.", JsonItemText.render(json, false));
        assertEquals("7 % X X.", JsonItemText.render(json, true));
        assertEquals("show", JsonItemText.render("{\"selector\":\"@a\",\"extra\":[\"show\"]}", false));
        assertEquals("§a原文", JsonItemText.render("\"§a原文\"", true));
    }

    @Test void malformedOrExplosiveTextCannotProducePartialMatches() {
        for (String invalid : List.of("", "[]", "null", "{", "{text:2}", "{\"text\":\"ok\"}{}", "[".repeat(70) + "1" + "]".repeat(70))) {
            assertNull(JsonItemText.render(invalid, false));
        }
        String pattern = "{\"translate\":\"unknown\",\"fallback\":\"%1$s%1$s\",\"with\":[";
        assertNull(JsonItemText.render(pattern.repeat(22) + "\"X\"" + "]}".repeat(22), true));
    }

    @Test void rawTagPathsStaySeparateFromVisibleNameAndLore() {
        var view = new LegacyItemView<Object>(Map.of("display", Map.of("Name", "{\"text\":\"A\",\"bold\":true}",
                "Lore", List.of("{\"text\":\"B\",\"strikethrough\":true}")), "rank", List.of(5), "CustomModelData", 42, "Potion", "minecraft:water")) {
            protected Object child(Object tag, String key) { return tag instanceof Map<?, ?> m ? m.get(key) : null; }
            protected String literal(Object tag) { return tag instanceof String s ? s : null; }
            protected String value(Object tag) { return tag.toString(); }
        };
        assertEquals("§lA", view.name(false));
        assertEquals("A", view.name(true));
        assertEquals(List.of("§mB"), view.lore(false));
        assertSame(view.lore(false), view.lore(false));
        assertEquals(List.of("B"), view.lore(true));
        assertEquals("42", view.component("minecraft:custom_model_data"));
        assertEquals("42", view.component("custom_model_data`floats`0"));
        assertEquals(false, view.exists("custom_model_data`floats`1"));
        assertEquals("minecraft:water", view.component("minecraft:potion_contents`potion"));
        assertEquals("5", view.component("custom_data`rank`0"));
        assertEquals(view.nbt("display.Name"), view.component("custom_name"));
        assertEquals(false, view.exists("damage"));
        assertNull(view.exists("unknown"));
    }
}
