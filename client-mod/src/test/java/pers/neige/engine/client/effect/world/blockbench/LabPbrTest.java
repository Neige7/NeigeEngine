package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonParser;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LabPbrTest {
    @Test void materialEncoding() {
        assertEquals(LabPbr.FLAT, LabPbr.normal(0x8080ff, false, 255, 255));
        assertEquals(0x0140c011, LabPbr.normal(0x4040fe, false, 17, 0));
        assertEquals(0x79404011, LabPbr.normal(0x4040fe, true, 17, 121));
        assertEquals(LabPbr.MATTE, LabPbr.mer(0x0000ff));
        assertEquals(0xfeffff00, LabPbr.mer(0xffff00));
        assertEquals(0x007f0a00, LabPbr.mer(0x7f0040));
        assertEquals(0x7fffff00, LabPbr.mer(0x808000));
    }

    @Test void alignmentAndIndependentFallback() throws Exception {
        val root = JsonParser.parseString("""
          {"textures":[{"group":"a","name":"base.png"},{"group":"a","pbr_channel":"normal","name":"normal.png"},
             {"group":"a","pbr_channel":"height","name":"height.png"},{"group":"a","pbr_channel":"ao","name":"ao.png"},
             {"group":"b","pbr_channel":"mer","name":"ignore.png"},{"group":"a","pbr_channel":"mer","name":"mer.png"}]}
          """).getAsJsonObject();
        val warnings = new ArrayList<String>();
        val sheet = new TextureSheet(root, "test:asset.bbmodel", "", path -> {
            assertFalse(path.endsWith("ignore.png"));
            val png = ByteBuffer.allocate(33);
            png.putLong(0x89504e470d0a1a0aL).putInt(13).putInt(0x49484452);
            png.putInt(path.endsWith("ao.png") ? 3 : 16).putInt(path.endsWith("base.png") ? 32 : 16);
            return png.array();
        }, false, warnings);
        val tile = sheet.material(JsonParser.parseString("{\"texture\":0}").getAsJsonObject()).tile();
        assertTrue(sheet.pbr);
        assertEquals(3, tile.channels.size());
        assertSame(tile.emission, tile.channels.get("mer"));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains(".ao"));
        assertTrue(sheet.skipMask(tile.emission));
        assertFalse(tile.channels.containsKey("mer"));
        assertNotNull(tile.channels.get("normal"));
    }
}
