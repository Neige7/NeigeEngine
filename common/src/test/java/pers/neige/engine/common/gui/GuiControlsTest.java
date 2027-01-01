package pers.neige.engine.common.gui;

import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class GuiControlsTest {
    @Test void defaultDefinitionsKeepTheirExactVersionOneEncoding() throws Exception {
        val legacy = new NbtCompound().putString("version", "1").putString("id", "menu");
        val expected = NbtCodec.encode(legacy);
        for (val definition : List.of(
            new GuiData("menu", null, null, null, null, null, null, null, null),
            new GuiData("menu", null, null, null, null, null, null, null, null, null),
            new GuiData("menu", null, null, null, null, null, null, null, null, null, null, null),
            new GuiData("menu", null, null, null, null, null, null, null, null, null, null, null, null, null),
            new GuiData("menu", null, null, null, null, null, null, null, null, null, null, null, null, null, null),
            GuiData.fromNbt(NbtCodec.decode(expected)),
            GuiData.fromNbt(legacy.putBoolean("backdrop", true).putString("close-key", "  ")))) {
            assertTrue(definition.isBackdrop());
            assertEquals("", definition.getCloseKey());
            assertArrayEquals(expected, NbtCodec.encode(definition.toNbt()));
        }
        val label = new GuiComponentData("plain", null, "label", Map.of("fit-width", false), null);
        assertFalse(label.toNbt().contains("values"));
        assertEquals(false, GuiComponentData.fromNbt(label.toNbt()).value("fit-width"));
    }

    @Test void compactRoundTripKeepsStylingAndBothActionLists() throws Exception {
        val post = Map.of("type", "post", "channel", "preview",
            "input", Map.of("button", "<gui::button>", "shift", "<gui::shift>"));
        val label = new GuiComponentData("caption", "", "label",
            Map.of("text", "书签 Bookmark", "fit-width", true, "align", "right", "font-scale", 1.25,
                "max-width", 40, "shadow", false), List.of("right", "middle"),
            Map.of("click", List.of("client-record: left"), "middle", List.of(post)));
        val definition = new GuiData("menu", "标题", 240, 130, 0, Map.of("name", "书签"), Map.of(),
            List.of(label), null, Map.of(), null, null, "session", Map.of(), "minecraft:default", false, "key.keyboard.e");
        val tag = NbtCodec.decode(NbtCodec.encode(definition.toNbt()));
        assertEquals("1", tag.getString("version", ""));
        val copy = GuiData.fromNbt(tag);
        assertFalse(copy.isBackdrop());
        assertEquals("key.keyboard.e", copy.getCloseKey());
        assertEquals("minecraft:default", copy.getTitleFont());
        assertEquals(0, copy.background());
        assertEquals(label.values(), copy.components().get(0).values());
        assertEquals(label.serverActions(), copy.components().get(0).serverActions());
        assertEquals(label.clientActions(), copy.components().get(0).clientActions());
        assertEquals(tag.toJava(), copy.toNbt().toJava());
    }
}
