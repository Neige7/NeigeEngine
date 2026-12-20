package pers.neige.engine.common;

import java.util.List;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.gui.GuiInputData;
import static org.junit.jupiter.api.Assertions.*;

class GuiInputDataTest {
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
