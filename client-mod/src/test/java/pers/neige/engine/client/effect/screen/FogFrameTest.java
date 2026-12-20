package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FogFrameTest {
    private static @NonNull JsonObject read(@NonNull FogFrame sample) {
        val state = new JsonObject();
        sample.write(state);
        return state;
    }

    @Test
    void drawingPublishesBothHalvesTogetherAndConsumesTheInputOnce() {
        val sample = new FogFrame();
        val data = new Object();
        sample.capture(data, 9, -15, 1000, 0x123456);
        assertEquals(0, read(sample).get("fog-frame").getAsLong());
        sample.draw(data, 9, 4, 16, 0x234567);
        val state = read(sample);
        assertEquals(9, state.get("fog-frame").getAsLong());
        assertEquals(9, state.get("fog-original-frame").getAsLong());
        assertEquals(-15, state.get("fog-original-start").getAsFloat());
        assertEquals(1000, state.get("fog-original-end").getAsFloat());
        assertEquals(0x123456, state.get("fog-original-color").getAsInt());
        assertEquals(4, state.get("fog-start").getAsFloat());
        assertEquals(16, state.get("fog-end").getAsFloat());
        assertEquals(0x234567, state.get("fog-color").getAsInt());
        sample.draw(data, 9, 4, 16, 0x234567);
        assertEquals(0, read(sample).get("fog-original-frame").getAsLong());
    }

    @Test
    void wrongCameraSequenceOrSessionCannotSupplyTheMissingInput() {
        val sample = new FogFrame();
        val first = new Object();
        val second = new Object();
        sample.capture(first, 1, 0, 1024, 0);
        sample.draw(first, 1, 0, 1024, 0);
        val previous = read(sample);
        sample.capture(second, 2, -160, 768, 1);
        assertEquals(previous, read(sample));
        sample.draw(first, 2, 0, 1024, 0);
        assertEquals(0, read(sample).get("fog-original-frame").getAsLong());
        val next = new FogFrame();
        next.draw(second, 2, -160, 768, 1);
        assertEquals(0, read(next).get("fog-original-frame").getAsLong());
        sample.draw(second, 3, -160, 768, 1);
        assertEquals(0, read(sample).get("fog-original-frame").getAsLong());
    }
}
