package pers.neige.engine.common.network;

import java.io.IOException;
import java.util.List;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import static org.junit.jupiter.api.Assertions.*;

class BlockAnimationCommandTest {
    @Test
    void playAndResetRoundTripOnlyInTheirOwnDimension() throws IOException {
        val dimension = "minecraft:overworld";
        val play = BlockAnimationCommand.parse(" play -1  65 20 水晶.旋转 ");
        val reset = BlockAnimationCommand.parse("reset -1 65 20");
        assertEquals(new BlockAnimationCommand(-1, 65, 20, "水晶.旋转"), play);
        assertEquals(new BlockAnimationCommand(-1, 65, 20, null), reset);
        assertEquals("reset", BlockAnimationCommand.parse("play 1 2 3 reset").clip());
        for (val command : List.of(play, reset)) {
            val data = NbtCodec.decode(NbtCodec.encode(command.data(dimension)));
            assertEquals(command, BlockAnimationCommand.read(data, dimension));
            assertNull(BlockAnimationCommand.read(data, "minecraft:the_nether"));
        }
    }

    @Test
    void malformedRequestsCannotRetargetOriginOrResetAnExistingClip() {
        val play = BlockAnimationCommand.parse("play 0 0 0 pulse");
        for (val field : List.of("dimension", "x", "y", "z", "clip")) {
            val data = play.data("world");
            data.remove(field);
            assertNull(BlockAnimationCommand.read(data, "world"), field);
            data.putLong(field, 0L);
            assertNull(BlockAnimationCommand.read(data, "world"), field);
        }
        for (val text : List.of("play 0 0 0", "reset 0 0 0 spin", "play 0 0 0 pulse extra", "spin 0 0 0",
            "play 1.0 2 3 foo", "reset 2147483648 2 0", "reset 30000000 0 0", "reset 0 0 -30000001")) {
            assertNull(BlockAnimationCommand.parse(text), text);
        }
        assertNotNull(BlockAnimationCommand.parse("play -30000000 -64 29999999 " + "x".repeat(128)));
        for (val name : List.of("", " ", "a b", "a\tb", "\u3000", "x".repeat(129))) {
            assertNull(BlockAnimationCommand.of(0, 0, 0, name));
        }
        assertNull(BlockAnimationCommand.read(play.data("world").putString("clip", " "), "world"));
    }
}
