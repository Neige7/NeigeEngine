package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Properties;
import lombok.val;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockModelLimitsTest {
    private static final String RESOURCE = "test:models/creature.geo.json";
    private static final String BONES = "neigeengine.bedrock.maxBones";
    private static final String CUBES = "neigeengine.bedrock.maxCubes";

    private static JsonArray skeleton(int bones, int cubes) {
        val entries = new JsonArray();
        for (int i = 0; i < bones; ++i) {
            val bone = new JsonObject();
            bone.addProperty("name", "bone" + i);
            if (i > 0) bone.addProperty("parent", "bone0");
            if (i < cubes) {
                val boxes = new JsonArray();
                for (int j = i; j < cubes; j += bones) boxes.add(new JsonObject());
                bone.add("cubes", boxes);
            }
            entries.add(bone);
        }
        return entries;
    }

    @Test
    void defaultsAreInclusiveAndReportActualCountsAcrossBones() {
        val limits = BedrockModelLimits.read(new Properties());
        assertEquals(256, limits.validate(RESOURCE, skeleton(256, 2048)).size());
        assertTrue(limits.validate(RESOURCE, skeleton(256, 1)).contains("bone255"));
        val bones = assertThrows(IllegalArgumentException.class,
            () -> limits.validate(RESOURCE, skeleton(257, 1)));
        assertTrue(bones.getMessage().contains(RESOURCE));
        assertTrue(bones.getMessage().contains("bones=257, limit=256"));
        val cubes = assertThrows(IllegalArgumentException.class,
            () -> limits.validate(RESOURCE, skeleton(2, 2049)));
        assertTrue(cubes.getMessage().contains(RESOURCE));
        assertTrue(cubes.getMessage().contains("cubes=2049, limit=2048"));
        val empty = assertThrows(IllegalArgumentException.class, () -> limits.validate(RESOURCE, skeleton(1, 0)));
        assertTrue(empty.getMessage().contains(RESOURCE));
        assertTrue(empty.getMessage().contains("cubes=0, minimum=1"));
    }

    @Test
    void onlyTheRequestedLimitChanges() {
        val properties = new Properties();
        properties.setProperty(BONES, "512");
        val larger = BedrockModelLimits.read(properties);
        assertEquals(512, larger.validate(RESOURCE, skeleton(512, 1)).size());
        assertThrows(IllegalArgumentException.class, () -> larger.validate(RESOURCE, skeleton(513, 1)));
        assertThrows(IllegalArgumentException.class, () -> larger.validate(RESOURCE, skeleton(1, 2049)));
        properties.setProperty(CUBES, "4096");
        assertEquals(512, BedrockModelLimits.read(properties).validate(RESOURCE, skeleton(512, 4096)).size());
        assertThrows(IllegalArgumentException.class,
            () -> BedrockModelLimits.read(properties).validate(RESOURCE, skeleton(512, 4097)));
    }

    @Test
    void rejectsInvalidSettingsIndependently() {
        val properties = new Properties();
        properties.setProperty(BONES, "1024");
        properties.setProperty(CUBES, "8192");
        val ceiling = BedrockModelLimits.read(properties);
        assertEquals(1024, ceiling.validate(RESOURCE, skeleton(1024, 8192)).size());
        for (String invalid : new String[]{"", "-1", "0", "1.5", "abc", "99999999999", "1025"}) {
            properties.setProperty(BONES, invalid);
            assertEquals(new BedrockModelLimits(256, 8192), BedrockModelLimits.read(properties));
        }
        properties.setProperty(BONES, "512");
        properties.setProperty(CUBES, "8193");
        assertEquals(new BedrockModelLimits(512, 2048), BedrockModelLimits.read(properties));
    }

    @Test
    void duplicateNamesHaveTheirOwnDiagnostic() {
        val entries = skeleton(2, 1);
        entries.get(1).getAsJsonObject().addProperty("name", "bone0");
        val limits = BedrockModelLimits.read(new Properties());
        val duplicate = assertThrows(IllegalArgumentException.class, () -> limits.validate(RESOURCE, entries));
        assertTrue(duplicate.getMessage().contains(RESOURCE));
        assertTrue(duplicate.getMessage().contains("duplicate bone 'bone0'"));
        assertFalse(duplicate.getMessage().contains("limit="));
    }

    @Test
    void duplicateNameCannotAddLogLines() {
        val entries = skeleton(2, 1);
        for (val entry : entries) entry.getAsJsonObject().addProperty("name", "arm\nleft\u2028tip");
        val limits = BedrockModelLimits.read(new Properties());
        val duplicate = assertThrows(IllegalArgumentException.class, () -> limits.validate(RESOURCE, entries));
        assertTrue(duplicate.getMessage().endsWith("duplicate bone 'arm?left?tip'"));
    }
}
