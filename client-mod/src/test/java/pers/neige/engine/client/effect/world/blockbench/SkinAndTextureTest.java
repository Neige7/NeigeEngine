package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonParser;
import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkinAndTextureTest {
    @Test void largestFourNormalizedAndNamespaceOverridesBareVertex() {
        val skin = new Skin();
        val palette = new Matrix4f[5];
        for (int i = 0; i < 5; i++) {
            val bone = JsonParser.parseString("{\"vertex_weights\":{\"a\":1,\"123456:a\":" + (i + 1) + "}}").getAsJsonObject();
            skin.add("bone" + i, bone, -1);
            palette[i] = new Matrix4f().translate(i == 0 ? 1000 : i, 0, 0);
        }
        val point = new Vector3f(3, 0, 0);
        skin.bind("123456-extra", "a", point, 3);
        skin.bind("123456-extra", "a", point, 8);
        skin.bind("other", "b", new Vector3f(), 13);
        skin.bind("other", "a", new Vector3f(), 18);
        assertTrue(skin.finish());
        val result = skin.deform(new float[23], palette, new Skin.Buffer());
        assertEquals(3 + 40f / 14, result[3], .0001);
        assertEquals(result[3], result[8]);
        assertEquals(0, result[13]);
        assertEquals(251.5f, result[18]);
    }

    private static @NonNull TextureTimeline timeline(@NonNull String json) {
        return TextureTimeline.read(JsonParser.parseString(json).getAsJsonObject(), 8, 24, 8, 8);
    }

    @Test void forwardReversePingPongCustomAndBlend() {
        assertArrayEquals(new int[]{0, 1, 2}, timeline("{}").frames());
        assertArrayEquals(new int[]{2, 1, 0}, timeline("{\"frame_order_type\":\"backwards\"}").frames());
        assertArrayEquals(new int[]{0, 1, 2, 1}, timeline("{\"frame_order_type\":\"back_and_forth\"}").frames());
        val frames = timeline("""
            {"frame_order_type":"custom","frame_time":2,"frame_order":"2 0:3 1:1","frame_interpolate":true}
            """);
        assertArrayEquals(new int[]{2, 2, 0, 0, 0, 1}, frames.frames());
        assertArrayEquals(new int[]{0, 0, 1, 1, 1, 2}, frames.next());
        assertEquals(.5f, frames.mix()[1]);
        assertEquals(2, frames.frame(8));
        assertEquals(0x80408080, TextureTimeline.blend(0xFF00FF00, 0x008000FF, .5f));
        for (val invalid : new String[]{"-1", "3", "0:0", "0:-1", "0:999999", "0:x", "1:1:1"}) {
            assertThrows(IllegalArgumentException.class, () -> timeline(
                "{\"frame_order_type\":\"custom\",\"frame_order\":\"" + invalid + "\"}"));
        }
    }
}
