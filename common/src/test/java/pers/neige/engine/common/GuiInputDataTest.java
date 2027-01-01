package pers.neige.engine.common;

import java.util.List;
import java.util.Map;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.NbtCodec;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.gui.GuiInputData;
import static org.junit.jupiter.api.Assertions.*;

class GuiInputDataTest {
    @Test
    void oldConstructorsAndImplicitEditorDefaultsKeepTheOriginalPacket() throws Exception {
        val defaults = Map.of("bordered", true, "placeholder", "", "placeholder-offset", List.of(0, 0),
            "submit-on-enter", false, "clear-on-submit", false, "trim-nonblank", false);
        for (val type : List.of("input", "textbox", "textarea")) {
            val old = new GuiInputData("textarea".equals(type), "textarea".equals(type) ? 1024 : 32);
            val input = GuiInputData.readOptions(type, defaults::get);
            assertEquals(old, input);
            assertTrue(input.values(false).isEmpty());
            val legacy = new GuiComponentData("name", "", type, Map.of(), null);
            val current = new GuiComponentData("name", "", type, input.values(false), null);
            assertArrayEquals(NbtCodec.encode(legacy.toNbt()), NbtCodec.encode(current.toNbt()));
            val decoded = GuiComponentData.fromNbt(NbtCodec.decode(NbtCodec.encode(legacy.toNbt())));
            assertEquals(old, GuiInputData.readOptions(type, decoded.values()::get));
        }
    }

    @Test
    void versionOneCarriesOnlyOptionalComponentValues() throws Exception {
        val post = Map.of("type", "post", "channel", "preview", "input", Map.of("subject", "<gui::input_draft>"));
        val fields = Map.of("max-length", 9, "bordered", false, "text-color", "#332211",
            "placeholder", "标题 / Title", "placeholder-color", "#80223344", "placeholder-offset", Map.of("x", -2, "y", 4),
            "submit-on-enter", Map.of("actions", post, "condition", "value.length > 0", "unfocused", true),
            "clear-on-submit", true, "trim-nonblank", true);
        val input = GuiInputData.readOptions("input", fields::get);
        assertEquals(0xFF332211, input.textColor());
        assertEquals(0x80223344, input.placeholderColor());
        assertEquals(List.of(post), input.submitOnEnter().actions());
        val component = new GuiComponentData("draft", "", "input", input.values(true), List.of(), Map.of());
        val gui = new GuiData("example", null, 160, 100, null, null, null, List.of(component), null);
        val packet = NbtCodec.decode(NbtCodec.encode(gui.toNbt()));
        assertEquals("1", packet.getString("version", ""));
        val decoded = GuiData.fromNbt(packet).components().get(0);
        assertEquals(input, GuiInputData.readOptions(decoded.type(), decoded.values()::get));
        assertEquals(new GuiInputData(false, 9), GuiInputData.read(decoded.type(), decoded.value("max-length")));
        assertTrue(decoded.serverActionsDeclared());
        assertTrue(decoded.serverActions().isEmpty());
    }

    @Test
    void postCannotSilentlyDiscardASubmissionGuard() {
        for (val post : List.of(Map.of("type", "post", "channel", "preview", "condition", "false"),
            Map.of("type", "post", "channel", "preview", "unfocused", true))) {
            for (val value : List.of(post, List.of(post), Map.of("actions", post))) {
                val fields = Map.of("submit-on-enter", value);
                assertThrows(IllegalArgumentException.class, () -> GuiInputData.readOptions("input", fields::get));
            }
        }
    }

    @Test
    void multilineNeverTakesOverEnterAndInvalidOptionsAreRejected() {
        val action = Map.of("submit-on-enter", "client-close", "clear-on-submit", true);
        assertNull(GuiInputData.readOptions("textarea", action::get).submitOnEnter());
        assertTrue(GuiInputData.readOptions("textarea", action::get).values(false).isEmpty());
        for (val bad : List.of(Map.of("placeholder-offset", List.of(1)), Map.of("text-color", "#invalid"),
            Map.of("bordered", "yes"), Map.of("submit-on-enter", true),
            Map.of("submit-on-enter", Map.of("actions", List.of())), Map.of("submit-on-enter",
                Map.of("actions", "client-close", "condition", "")))) {
            assertThrows(IllegalArgumentException.class, () -> GuiInputData.readOptions("input", bad::get));
        }
    }

    @Test
    void singleLineAliasesKeepNativeLimits() {
        for (val type : List.of("input", "textbox")) {
            assertTrue(GuiInputData.isInput(type));
            val input = GuiInputData.read(type, null);
            assertFalse(input.multiline());
            assertEquals(32, input.maxLength());
            assertEquals("标题", input.normalize("标\r\n题"));
        }
        assertFalse(GuiInputData.isInput("label"));
    }

    @Test
    void normalizesMultilineAndKeepsSurrogatePairsIntact() {
        assertTrue(GuiInputData.isInput("textarea"));
        assertEquals(1024, GuiInputData.read("textarea", null).maxLength());
        val area = GuiInputData.read("textarea", 5);
        assertTrue(area.multiline());
        assertEquals("甲\n乙\n丙", area.normalize("甲\r\n乙\r丙"));
        assertEquals("甲\n乙𠀀", area.normalize("甲\n乙𠀀丁"));
        assertEquals("甲\n乙丁", area.normalize("甲\n乙丁𠀀"));
    }

    @Test
    void formLimitsCountNewlinesAndSupplementaryCharactersInUtf16() {
        val title = GuiInputData.read("input", 40);
        val body = GuiInputData.read("textarea", 1024);
        val subject = "题".repeat(38) + "𠮷";
        val text = "文".repeat(1021) + "\n𠮷";
        assertEquals(40, subject.length());
        assertEquals(1024, text.length());
        assertEquals(subject, title.normalize(subject + "外"));
        assertEquals(text, body.normalize(text.replace("\n", "\r\n") + "外"));
        assertEquals("题".repeat(39), title.normalize("题".repeat(39) + "𠮷"));
        assertEquals("文".repeat(1022) + "\n", body.normalize("文".repeat(1022) + "\r𠮷"));
    }

    @Test
    void limitsAreBoundedIntegers() {
        for (val invalid : List.of(false, "30", 0, -1, 1.5, 4097, Long.MAX_VALUE)) {
            assertThrows(IllegalArgumentException.class, () -> GuiInputData.read("input", invalid));
        }
        assertEquals(4096, GuiInputData.read("textarea", 4096).maxLength());
    }
}
