package pers.neige.engine.common.item;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CostumeCommandTest {
    @Test void originalCommandsNeedNoExtension() {
        for (String slot : new String[]{"head", "chest", "legs", "feet"}) {
            var command = CostumeCommand.parse(slot + " crystal-gear");
            assertFalse(command.extended());
            assertEquals("crystal-gear/" + slot, command.view());
            assertFalse(CostumeCommand.parse(slot + " restore").extended());
        }
    }

    @Test void customKeysAndImmutableDyes() {
        var command = CostumeCommand.parse("head:发型@255 hair root=abcdef Left=00FF00");
        assertEquals("hair/head", command.view());
        assertTrue(command.extended());
        assertEquals(255, command.layer());
        assertEquals("head:发型@255", command.slot());
        assertEquals(0xffabcdef, command.dyes().get("root"));
        assertEquals(0xff00ff00, command.dyes().get("Left"));
        assertThrows(UnsupportedOperationException.class, () -> command.dyes().clear());
        assertTrue(CostumeCommand.parse("chest cape ribbon=000000").extended());
        assertTrue(CostumeCommand.parse("head:发型 restore").extended());
        assertEquals(0, CostumeCommand.parse("head:发型 hair").layer());
    }

    @Test void maskChannelsCoexistWithBoneNames() {
        var layer = CostumeCommand.parse("head:hat@2 hat @r=112233 @g=4499aa @b=FF0088 r=ffffff");
        assertTrue(layer.extended());
        assertEquals(0xff112233, layer.dyes().get("@r"));
        assertEquals(0xff4499aa, layer.dyes().get("@g"));
        assertEquals(0xffff0088, layer.dyes().get("@b"));
        assertEquals(-1, layer.dyes().get("r"));
        assertNull(CostumeCommand.parse("head hat @a=112233"));
        assertNull(CostumeCommand.parse("head hat @r=112233 @r=445566"));
        assertNull(CostumeCommand.parse("head restore @r=ff0033"));
    }

    @Test void rejectInvalidCommandsBeforeSending() {
        for (String input : new String[]{"", "head", "gui logo", "head: hat", "head:hair@0 hat",
            "head:hair@256 hat", "head:hair@-1 hat", "head:a:b hat", "head hat/bad", "head hat foo=fff",
            "head hat foo=GGGGGG", "head hat x=123456 x=010203", "head restore x=112233",
            "head:" + "x".repeat(49) + " cap", "head " + "a".repeat(2048)}) {
            assertNull(CostumeCommand.parse(input), input);
        }
        StringBuilder max = new StringBuilder("head cap");
        for (int i = 0; i < 16; i++) max.append(" b").append(i).append("=FFFFFF");
        assertNotNull(CostumeCommand.parse(max.toString()));
        assertNotNull(CostumeCommand.parse(max + " @r=112233 @g=223344 @b=334455"));
        assertNull(CostumeCommand.parse(max + " b16=ffffff"));
    }
}
