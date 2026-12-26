package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class YsmPlayerPackTest {
    private final Map<String, String> files = new HashMap<>();
    private final NbtCompound preset = new NbtCompound().putString("ysm", "demo:hero/ysm.json");
    private final JsonObject manifest = JsonParser.parseString("""
        {"spec":2,"properties":{"height_scale":0.85,"default_texture":"one","extra_animation_buttons":[
        {"config_forms":[{"type":"checkbox","value":"v.hat"}]}]},"files":{"player":{
        "model":{"main":"models/body.json"},"texture":["skin/two.png","skin/one.png"],
        "animation":{"main":"actions/main.json"}}}}
        """).getAsJsonObject();

    YsmPlayerPackTest() {
        files.put("demo:hero/models/body.json", """
            {"minecraft:geometry":[{"description":{"texture_width":64,"texture_height":64},
             "bones":[{"name":"RightHandLocator","pivot":[4,5,6],"cubes":[{"origin":[1,2,3],
             "size":[5,6,7],"uv":{"up":{"uv":[3,7],"uv_size":[6,-4]}}}]}]}]}
            """);
        files.put("demo:hero/actions/main.json", """
            {"animations":{"idle":{"loop":true,"bones":{"RightHandLocator":{
            "rotation":[15,"ysm.head_yaw",4],"scale":"v.hat??1"},"absent":{"rotation":[0,0,0]}}},
            "empty":{"loop":true}}}
            """);
    }

    private YsmPlayerPack.Source read() throws IOException {
        files.put("demo:hero/ysm.json", manifest.toString());
        return YsmPlayerPack.load(preset, id -> {
            if (!files.containsKey(id)) throw new IOException(id);
            return files.get(id).getBytes(StandardCharsets.UTF_8);
        });
    }

    @Test void usesManifestPathsAndBakesOnlyOnce() throws Exception {
        var source = read();
        assertEquals("demo:hero/skin/one.png", source.texture());
        assertEquals(.85, source.scale());
        var bone = source.body().getAsJsonArray("bones").get(0).getAsJsonObject();
        assertEquals(-4, bone.getAsJsonObject("locators").getAsJsonObject("RightHandLocator")
            .getAsJsonArray("offset").get(0).getAsInt());
        var cube = bone.getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals(-6, cube.getAsJsonArray("origin").get(0).getAsInt());
        assertEquals(9, cube.getAsJsonObject("uv").getAsJsonObject("up").getAsJsonArray("uv").get(0).getAsInt());
        assertEquals(source.body(), read().body());
        assertEquals(1, source.animation().getAsJsonObject("animations").size());
        assertTrue(source.missingBones().contains("absent"));
        assertTrue(source.animation().toString().contains("math.min_angle"));
        assertTrue(source.animation().toString().contains("-15"));
    }

    @Test void appearanceIsScopedToPreset() throws Exception {
        var original = read();
        preset.putString("ysm-texture","two").putCompound("ysm-options", new NbtCompound().putBoolean("hat", false));
        var next = read();
        assertEquals("demo:hero/skin/two.png", next.texture());
        assertEquals(Map.of("v.hat", false), next.choices());
        assertTrue(original.choices().isEmpty());
        assertTrue(original.animation().toString().contains("v.hat??1"));
        assertFalse(next.animation().toString().contains("v.hat"));
        preset.putCompound("ysm-options", new NbtCompound().putBoolean("undeclared", true));
        assertThrows(IllegalArgumentException.class, this::read);
    }

    @Test void rejectsMixedInputsAndOutsidePaths() {
        preset.putString("geometry", "demo:old.bbmodel");
        assertThrows(IllegalArgumentException.class, this::read);
        preset.remove("geometry");
        for (String path : new String[]{"../main.json","/main.json","other:main.json","a\\b.json","a//b.json","../ysm.json"}) {
            manifest.getAsJsonObject("files").getAsJsonObject("player").getAsJsonObject("model").addProperty("main", path);
            assertThrows(IllegalArgumentException.class, this::read);
        }
    }

    @Test void errorsPointToMissingParts() {
        files.remove("demo:hero/actions/main.json");
        assertEquals("demo:hero/actions/main.json", assertThrows(IOException.class, this::read).getMessage());
        manifest.addProperty("spec", 3);
        assertThrows(IllegalArgumentException.class, this::read);
    }

    @Test void rejectsInvalidNamespaceBeforeReadingResources() {
        for (String namespace : new String[]{".", ".."}) {
            preset.putString("ysm", namespace + ":hero/ysm.json");
            assertThrows(IllegalArgumentException.class, this::read);
        }
    }

    @Test void rejectsInvalidOptionTypesAndEmptyIdle() {
        preset.putString("ysm-options", "hat");
        assertThrows(IllegalArgumentException.class, this::read);
        preset.remove("ysm-options");
        files.put("demo:hero/actions/main.json", """
            {"animations":{"idle":{"bones":{"RightHandLocator":{}}}}}
            """);
        assertThrows(IllegalArgumentException.class, this::read);
    }

    @Test void authoredHandsAcceptVanillaGripAndExplicitOptOut() throws Exception {
        files.computeIfPresent("demo:hero/models/body.json", (k,v) -> v.replace("\"bones\":[",
            "\"bones\":[{\"name\":\"RightHand\"},"));
        var rig = read().animation().getAsJsonObject("neigeengine:player_rig");
        assertNotNull(rig);
        assertTrue(rig.has("right"));
        assertFalse(rig.has("left"));
        assertTrue(rig.getAsJsonObject("right").getAsJsonObject("items").getAsJsonObject("minecraft:bow")
            .getAsJsonObject("using").has("support"));
        preset.putBoolean("ysm-grip", false);
        assertFalse(read().animation().has("neigeengine:player_rig"));
    }

    @Test void rejectsUnsupportedQueriesAndDuplicateBones() {
        files.computeIfPresent("demo:hero/actions/main.json", (k,v) -> v.replace("ysm.head_yaw","ysm.unknown"));
        assertThrows(IllegalArgumentException.class, this::read);
        files.computeIfPresent("demo:hero/models/body.json", (k,v) -> v.replace("\"bones\":[",
            "\"bones\":[{\"name\":\"RightHandLocator\"},"));
        assertTrue(assertThrows(IllegalArgumentException.class, this::read).getMessage().contains("duplicate bone"));
    }
}
