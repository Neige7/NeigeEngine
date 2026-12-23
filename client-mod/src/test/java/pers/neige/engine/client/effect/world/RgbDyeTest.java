package pers.neige.engine.client.effect.world;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RgbDyeTest {
    private final RgbDye dye = new RgbDye(0xff00ffff, 0xffff00ff, 0xffffff00);

    @Test void primaryChannelsAreIndependent() {
        assertEquals(0x7f003456, dye.apply(0x7f123456, 0xffff0000));
        assertEquals(0x7f120056, dye.apply(0x7f123456, 0xff00ff00));
        assertEquals(0x7f123400, dye.apply(0x7f123456, 0xff0000ff));
    }

    @Test void coverageAndMixedChannels() {
        assertEquals(0xff7fffff, dye.apply(-1, 0x80ff0000));
        assertEquals(0xff7fffff, dye.apply(-1, 0xff800000));
        assertEquals(0xff8080ff, dye.apply(-1, 0xffffff00));
        assertEquals(0xffaaaaaa, dye.apply(-1, -1));
    }

    @Test void unselectedOrTransparentPixelsRetainOriginalBytes() {
        assertEquals(0x00abcdef, dye.apply(0x00abcdef, -1));
        assertEquals(0xffabcdef, dye.apply(0xffabcdef, 0x00ffffff));
        assertEquals(0xffabcdef, dye.apply(0xffabcdef, 0xff000000));
        var redOnly = RgbDye.from(Map.of("@r", 0xff010203, "root", 0xff123456));
        assertEquals(0xff010203, redOnly.apply(-1, 0xffff0000));
        assertEquals(-1, redOnly.apply(-1, 0xff00ff00));
        assertEquals(RgbDye.NONE, RgbDye.from(Map.of("r", 0xff000000)));
    }
}
