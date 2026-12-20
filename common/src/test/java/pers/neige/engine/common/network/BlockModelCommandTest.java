package pers.neige.engine.common.network;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlockModelCommandTest {
    @Test
    void overlayAndRestoreKeepTheFourTokenFormat() {
        assertEquals(new BlockModelCommand("crystal", -1, 65, 15, false), BlockModelCommand.parse("crystal -1 65 15"));
        assertEquals(new BlockModelCommand("restore", -1, 65, 15, false), BlockModelCommand.parse(" restore -1 65 15 "));
        assertEquals(new BlockModelCommand("crystal", -1, 65, 15, true), BlockModelCommand.parse("crystal  -1 65 15 replace"));
        assertEquals(ClientCapabilities.BLOCK_REPLACEMENT, ClientCapabilities.SUPPORTED & ClientCapabilities.BLOCK_REPLACEMENT);
    }

    @Test
    void rejectsUnknownModesAndNonIntegerPositions() {
        for (String text : List.of("", "crystal 1 2", "crystal 1 2.5 3", "restore 1 2 3 replace",
            "crystal 1 2 3 hide", "crystal 1 2 3 replace extra", "crystal 1 2 99999999999 replace")) {
            assertNull(BlockModelCommand.parse(text), text);
        }
    }
}
