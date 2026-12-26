package pers.neige.engine.client.gui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.media.impl.GifDecoder;
import static org.junit.jupiter.api.Assertions.*;

class GifScreenTest {
    // 3 x 2 transparent canvas, first image is an opaque red pixel at (2,1).
    private byte[] sample() {
        return HexFormat.of().parseHex("47494638396103000200800000000000ff0000"
            + "21f90409050000002c02000100010001000002024c0100"
            + "21f90409080000002c00000000010001000002024c01003b");
    }
    @Test void firstPatchAndDisposalRespectTheScreen() throws Exception {
        var frames = GifDecoder.decode(new ByteArrayInputStream(sample()));
        assertEquals(2, frames.size());
        assertEquals(3, frames.get(0).width());
        assertEquals(2, frames.get(0).height());
        assertEquals(50000000L, frames.get(0).durationNanos());
        assertEquals(80000000L, frames.get(1).durationNanos());
        assertArrayEquals(new int[]{0,0,0,0,0,0xffff0000}, frames.get(0).argb());
        assertArrayEquals(new int[]{0xffff0000,0,0,0,0,0}, frames.get(1).argb());
    }
    @Test void anOffsetCannotExceedTheScreen() {
        byte[] bytes=sample();
        bytes[6]=2;
        assertThrows(IOException.class, () -> GifDecoder.decode(new ByteArrayInputStream(bytes)));
    }
    @Test void logicalDimensionsAreValidatedBeforeAllocation() {
        byte[] bytes=sample();
        bytes[7]=17;
        assertThrows(IOException.class, () -> GifDecoder.decode(new ByteArrayInputStream(bytes)));
    }
    @Test void worldBudgetUsesLogicalAreaAcrossPatches() {
        byte[] bytes=sample();
        bytes[6]=bytes[8]=0;
        bytes[7]=bytes[9]=16;
        IOException e=assertThrows(IOException.class, () -> GifDecoder.decodeFrames(new ByteArrayInputStream(bytes), true));
        assertTrue(e.getMessage().contains("budget"));
    }
}
