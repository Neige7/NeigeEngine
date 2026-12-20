package pers.neige.engine.common.network;

import java.io.IOException;
import java.util.List;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;
import static org.junit.jupiter.api.Assertions.*;

class NavigationStyleTest {
    @Test
    void allModesRoundTripWithoutInventingAnArrowForLines() throws IOException {
        for (val style : List.of(new NavigationStyle(false, true, false, null),
            new NavigationStyle(true, false, false, null), new NavigationStyle(true, true, true, null),
            new NavigationStyle(true, false, true, "route.custom"))) {
            val data = style.data();
            assertEquals(style.arrow(), data.contains("pointing"));
            assertEquals(style.model() != null, data.contains("model"));
            assertEquals(style, NavigationStyle.read(NbtCodec.decode(NbtCodec.encode(data))));
        }
    }

    @Test
    void rejectsMissingCoercedOrConflictingWireFields() {
        assertNull(NavigationStyle.read(null));
        val arrow = new NavigationStyle(true, false, false, null);
        for (val key : List.of("arrow", "ground-line", "pointing")) {
            val data = arrow.data();
            data.remove(key);
            assertNull(NavigationStyle.read(data));
            assertNull(NavigationStyle.read(data.putInt(key, 1)));
        }
        for (val key : List.of("arrow", "ground-line")) {
            assertNull(NavigationStyle.read(arrow.data().putString(key, "true")));
            assertNull(NavigationStyle.read(arrow.data().putTag(key, NbtTag.byteValue(2))));
        }
        val line = new NavigationStyle(false, true, false, null);
        assertNull(NavigationStyle.read(line.data().putString("pointing", "target")));
        assertNull(NavigationStyle.read(line.data().putString("model", "crystal")));
        assertNull(NavigationStyle.read(line.data().putBoolean("ground-line", false)));
        assertNull(NavigationStyle.read(arrow.data().putBoolean("enabled", true)));
        assertNull(NavigationStyle.read(arrow.data().putString("pointing", "other")));
        assertNull(NavigationStyle.read(arrow.data().putInt("model", 1)));
        assertThrows(IllegalArgumentException.class, () -> new NavigationStyle(false, false, false, null));
        assertThrows(IllegalArgumentException.class, () -> new NavigationStyle(false, true, true, null));
        assertThrows(IllegalArgumentException.class, () -> new NavigationStyle(false, true, false, "crystal"));
    }

    @Test
    void idsMustFitOneCommandTokenWithoutLosingUnicodeOrDots() {
        assertTrue(NavigationStyle.validId("导航.方向"));
        assertTrue(NavigationStyle.validId("路".repeat(128)));
        assertFalse(NavigationStyle.validId(null));
        val arrow = new NavigationStyle(true, false, false, null);
        for (val id : List.of("", "x y", "x\t", "\0", "a\u00a0b", "\ud800", "\udc00", "路".repeat(129))) {
            assertFalse(NavigationStyle.validId(id));
            assertNull(NavigationStyle.read(arrow.data().putString("model", id)));
            assertThrows(IllegalArgumentException.class, () -> new NavigationStyle(true, false, false, id));
        }
    }
}
