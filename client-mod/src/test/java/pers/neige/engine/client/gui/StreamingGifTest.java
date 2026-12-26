package pers.neige.engine.client.gui;

import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.media.MediaFrame;
import pers.neige.engine.client.media.impl.GifDecoder;
import static org.junit.jupiter.api.Assertions.*;

class StreamingGifTest {
    private byte[] sample() throws IOException {
        try(var resource = getClass().getResourceAsStream("/assets/neigeengine/media/test.gif")){
            assertNotNull(resource);
            return resource.readAllBytes();
        }
    }
    @Test void identicalPixelsTimingAndOrder() throws Exception {
        byte[] data = sample();
        List<MediaFrame> original = GifDecoder.decode(new ByteArrayInputStream(data));
        assertEquals(2,original.size());
        List<MediaFrame> seen = new ArrayList<>();
        GifDecoder.decodeEach(new ByteArrayInputStream(data),false,(id, frame) -> {
            assertEquals(seen.size(),id);
            assertEquals(original.get(id).durationNanos(),frame.durationNanos());
            assertArrayEquals(original.get(id).argb(),frame.argb());
            seen.add(frame);
            return true;
        });
        assertEquals(original.size(),seen.size());
    }
    @Test void cancellableAtFrameBoundary() throws Exception {
        List<Integer> seen = new ArrayList<>();
        GifDecoder.decodeEach(new ByteArrayInputStream(sample()),false,(id,f)->{
            seen.add(id);return false;
        });
        assertEquals(List.of(0),seen);
    }
}
