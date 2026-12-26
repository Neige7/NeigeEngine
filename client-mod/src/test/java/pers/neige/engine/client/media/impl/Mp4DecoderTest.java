package pers.neige.engine.client.media.impl;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.jcodec.api.PictureWithMetadata;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Rect;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Mp4DecoderTest {
    private static PictureWithMetadata frame(int i) {
        return PictureWithMetadata.createPictureWithMetadata(
            Picture.create(2, 2, ColorSpace.RGB), i * 0.04, 0.04);
    }

    @Test void croppedPixelsUseCodedStrideAndLevelOffset() throws Exception {
        var p = Picture.create(5, 4, ColorSpace.RGB);
        p.setCrop(new Rect(1, 1, 2, 2));
        int[] colors = {0, 0x0102ff, 0x80ff7f, 0xffffff};
        for (int i = 0; i < 4; i++) {
            int start = ((1 + i / 2) * 5 + 1 + i % 2) * 3;
            for (int c = 0; c < 3; c++)
                p.getPlaneData(0)[start+c] = (byte)(((colors[i] >> (16 - c*8)) & 255) - 128);
        }
        var f = Mp4Decoder.toFrame(PictureWithMetadata.createPictureWithMetadata(p, 0, .04));
        assertEquals(2, f.width());
        assertEquals(2, f.height());
        assertEquals(40_000_000L, f.durationNanos());
        assertArrayEquals(new int[]{0xff000000, 0xff0102ff, 0xff80ff7f, 0xffffffff}, f.argb());
        p.setCrop(new Rect(4,1,2,2));
        assertThrows(IOException.class, () -> Mp4Decoder.toFrame(PictureWithMetadata.createPictureWithMetadata(p, 0, .04)));
    }

    @Test void limited709LumaUsesVideoRange() throws Exception {
        var p = Picture.create(2, 2, ColorSpace.YUV420);
        p.getPlaneData(0)[0] = -112;
        p.getPlaneData(0)[1] = 107;
        var coded = PictureWithMetadata.createPictureWithMetadata(p, 0, .04);
        var f = Mp4Decoder.toFrame(coded, true);
        assertEquals(0xff000000, f.argb()[0]);
        assertEquals(0xffffffff, f.argb()[1]);
        p.getPlaneData(2)[0] = 50;
        var red = Mp4Decoder.toFrame(coded, true);
        assertEquals(0xff5a0000, red.argb()[0]);
    }

    @Test void displayOrderFollowsPtsAcrossDecodeBoundaries() throws Exception {
        var order = List.of(0,4,1,2,3,8,6,5,7,9).iterator();
        var seen = new ArrayList<Integer>();
        Mp4Decoder.play(() -> order.hasNext() ? frame(order.next()) : null, () -> false,
            (pts, f) -> seen.add((int)Math.round(pts / .04)));
        assertEquals(List.of(0,1,2,3,4,5,6,7,8,9), seen);
    }

    @Test void stopsWithPendingFramesAndNeverReadsPastClose() throws Exception {
        var order = List.of(0,4,1,2,3).iterator();
        var seen = new ArrayList<Integer>();
        Mp4Decoder.play(() -> frame(order.next()), () -> seen.size() == 2,
            (pts, f) -> seen.add((int)Math.round(pts / .04)));
        assertEquals(List.of(0,1), seen);
        assertEquals(2, order.next().intValue());
    }
}
