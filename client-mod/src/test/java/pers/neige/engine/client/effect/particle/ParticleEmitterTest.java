package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleEmitterTest {
    private static @NonNull JsonObject sample(@NonNull String name) throws IOException {
        try (val input = ParticleEmitterTest.class.getResourceAsStream("/assets/neigeengine/particles/" + name + ".particle.json")) {
            assertNotNull(input);
            return BedrockParticles.read(input);
        }
    }

    @Test
    void oversizedJsonStopsAtTheFirstExcessByte() {
        val bytes = new ByteArrayInputStream(new byte[200_000]);
        assertThrows(IOException.class, () -> BedrockParticles.read(bytes));
        assertEquals(200_000 - 128 * 1024 - 1, bytes.available());
    }

    @Test
    void allShippedFilesHaveBoundedNumericEmitters() throws Exception {
        for (val id : new String[]{"sparks", "tip", "bounce", "expire", "drizzle", "embers"}) {
            val effect = sample(id);
            val emitter = new ParticleEmitter(effect.getAsJsonObject("components"));
            val appearance = new ParticleAppearance(effect, emitter.life, emitter.active);
            assertTrue(appearance.width.at(0, 0) > 0, id);
            assertTrue(emitter.limit > 0 && emitter.limit <= (emitter.collision == null ? 256 : 64), id);
            assertTrue(emitter.end(1) > 0);
        }
    }

    @Test
    void instantDiscRepeatsWithIndependentCurvesAndUv() throws Exception {
        val effect = sample("embers");
        val emitter = new ParticleEmitter(effect.getAsJsonObject("components"));
        val appearance = new ParticleAppearance(effect, emitter.life, emitter.active);
        assertTrue(emitter.local && emitter.rotate);
        assertEquals(16, emitter.end(0));
        assertEquals(16, emitter.end(1.95f));
        assertEquals(32, emitter.end(2));
        assertEquals(2, emitter.birth(16));
        for (val seed : emitter.seeds) {
            assertEquals(0.46, seed.offset().length(), 0.0001);
            assertEquals(0, seed.offset().z);
        }
        assertEquals(0.05f, appearance.width.at(0, 0), 0.0001);
        assertEquals(0.18f, appearance.width.at(1.6f / 3, 0), 0.0001);
        assertEquals(26, appearance.color(1.6f, 0) >>> 24);
        assertEquals(7, appearance.sheet.frame(0.73f, 1.6f));
        assertEquals(0, appearance.sheet.frame(0.8f, 1.6f));
        assertEquals(0.125f, appearance.sheet.dv());
    }

    @Test
    void steadyBoxPausesAndRetainsWorldPositions() throws Exception {
        val emitter = new ParticleEmitter(sample("drizzle").getAsJsonObject("components"));
        assertFalse(emitter.local);
        assertEquals(0, emitter.end(0));
        assertEquals(32, emitter.end(2.49f));
        assertEquals(33, emitter.end(2.57f));
        assertEquals(2.5625f, emitter.birth(32));
        for (val seed : emitter.seeds) {
            assertTrue(Math.abs(seed.offset().x) <= 0.65 && Math.abs(seed.offset().y) <= 0.12 && Math.abs(seed.offset().z) <= 0.65);
            assertEquals(-2.1f, seed.velocity().y);
        }
    }

    @Test
    void refusesUnknownExpressionsAndFramesOutsideImage() throws Exception {
        val effect = sample("embers");
        val size = effect.getAsJsonObject("curves").getAsJsonObject("variable.size");
        size.addProperty("input", "variable.particle_age + 5");
        assertThrows(IllegalArgumentException.class, () -> new ParticleAppearance(effect, 1, 1));
        size.addProperty("input", "variable.particle_age");
        size.addProperty("type", "bezier");
        size.add("nodes", JsonParser.parseString("[0,0,1,1]"));
        assertEquals(0.5f, new ParticleAppearance(effect, 1, 1).width.at(0.5f, 0));
        val sheet = effect.getAsJsonObject("components").getAsJsonObject("minecraft:particle_appearance_billboard")
            .getAsJsonObject("uv").getAsJsonObject("flipbook");
        sheet.addProperty("stretch_to_lifetime", true);
        assertEquals(4, new ParticleAppearance(effect, 2, 1).sheet.frame(1, 2));
        sheet.addProperty("max_frame", 9);
        assertThrows(IllegalArgumentException.class, () -> new ParticleAppearance(effect, 1, 1));
    }

    @Test
    void rejectsEmptySteadyEmissionAndNegativeDimensions() throws Exception {
        val components = sample("drizzle").getAsJsonObject("components");
        val rate = components.getAsJsonObject("minecraft:emitter_rate_steady");
        rate.addProperty("spawn_rate", 0.1);
        assertThrows(IllegalArgumentException.class, () -> new ParticleEmitter(components));
        rate.addProperty("spawn_rate", 20);
        components.getAsJsonObject("minecraft:emitter_shape_box").add("half_dimensions", JsonParser.parseString("[1,-1,1]"));
        assertThrows(IllegalArgumentException.class, () -> new ParticleEmitter(components));
    }

    @Test
    void collisionAndEmissionStayBounded() throws Exception {
        val components = sample("drizzle").getAsJsonObject("components");
        val rate = components.getAsJsonObject("minecraft:emitter_rate_steady");
        rate.addProperty("max_particles", 50_000);
        rate.addProperty("spawn_rate", 50_000);
        val emitter = new ParticleEmitter(components);
        assertEquals(64, emitter.limit);
        assertEquals(512, emitter.end(1));
        components.getAsJsonObject("minecraft:particle_motion_dynamic").addProperty("linear_drag_coefficient", -1);
        assertThrows(IllegalArgumentException.class, () -> new ParticleEmitter(components));
    }
}
