package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleChannelsTest {
    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }

    private static JsonObject burst() {
        return json("""
            {"minecraft:emitter_rate_instant":{"num_particles":5},
             "minecraft:emitter_shape_point":{"direction":[0,0,0]},
             "minecraft:particle_initial_speed":0,
             "minecraft:particle_lifetime_expression":{"max_lifetime":"1+v.particle_random_2"},
             "minecraft:particle_initial_spin":{"rotation":"360*v.particle_random_2","rotation_rate":45},
             "minecraft:particle_motion_parametric":{
                "relative_position":["2*math.cos(360*v.particle_age)","2*math.sin(360*v.particle_age)",1],
                "rotation":"90*v.particle_age"}}
             """);
    }

    @Test
    void zeroSpeedDoesNotNormalizeAZeroVectorAndNonzeroSpeedNeedsAnAxis() {
        val input = burst();
        val emitter = new ParticleEmitter(input);
        for (val seed : emitter.seeds) {
            assertTrue(seed.velocity().isFinite());
            assertEquals(0, seed.velocity().lengthSquared());
            assertTrue(seed.life() >= 1 && seed.life() < 2);
            assertEquals(360 * (seed.life() - 1), seed.rotation(), 0.0001);
        }
        input.addProperty("minecraft:particle_initial_speed", 1);
        assertThrows(IllegalArgumentException.class, () -> new ParticleEmitter(input));
    }

    @Test
    void unrelatedMetadataDoesNotReseedMotion() {
        val input = burst();
        val before = new ParticleEmitter(input).seeds[0];
        input.addProperty("description", "different label");
        assertEquals(before, new ParticleEmitter(input).seeds[0]);
    }

    @Test
    void orbitCanDeriveTheTangentOrSpecifyItExplicitly() {
        val input = burst();
        val emitter = new ParticleEmitter(input);
        val seed = emitter.seeds[0];
        val p = new Vector3f();
        val v = new Vector3f();
        emitter.path.sample(0.25f, 0.25f, seed, p, v, true);
        assertTrue(p.equals(new Vector3f(0, 2, 1), 1e-5f));
        assertTrue(v.x < -12 && Math.abs(v.y) < 0.05f);
        assertEquals(22.5f, emitter.path.rotation().at(0.25f, 0.25f, seed.life(), seed.id()));
        input.getAsJsonObject("minecraft:particle_motion_parametric")
            .add("direction", JsonParser.parseString("[0,\"1+v.particle_age\",0]"));
        new ParticleEmitter(input).path.sample(0.25f, 0.25f, seed, p, v, true);
        assertEquals(new Vector3f(0, 1.25f, 0), v);
        input.add("minecraft:particle_motion_dynamic", new JsonObject());
        assertThrows(IllegalArgumentException.class, () -> new ParticleEmitter(input));
    }

    @Test
    void handlesAnimatedWidthColorAndGradientAlpha() {
        val effect = json("""
            {"components":{"minecraft:particle_appearance_billboard":{
                "size":["0.5*(1-v.particle_age/v.particle_lifetime)",0.1]},
                "minecraft:particle_appearance_tinting":{"color":{
                    "interpolant":"v.particle_age/v.particle_lifetime",
                    "gradient":{"1":"#000000FF","0":[1,0,0,1]}}}}}
            """);
        val appearance = new ParticleAppearance(effect, 2, 2);
        assertEquals(0.25f, appearance.width.at(1, 1, 2, 0));
        assertEquals(0xFFFF0000, appearance.color(0, 0, 2, 0));
        assertEquals(0x80800080, appearance.color(1, 1, 2, 0));
        assertEquals(0x000000FF, appearance.color(2, 2, 2, 0));
        val stops = effect.getAsJsonObject("components").getAsJsonObject("minecraft:particle_appearance_tinting")
            .getAsJsonObject("color").getAsJsonObject("gradient");
        stops.addProperty("1.0", "#111111");
        assertThrows(IllegalArgumentException.class, () -> new ParticleAppearance(effect, 1, 1));
    }

    @Test
    void curveTimeUsesEachParticleLifetime() {
        val effect = json("""
            {"curves":{"variable.width":{"input":"variable.particle_age/variable.particle_lifetime","nodes":[0,1]},
                       "variable.height":{"input":"variable.particle_age","horizontal_range":"variable.particle_lifetime","nodes":[0,1]}},
             "components":{"minecraft:particle_appearance_billboard":{"size":["variable.width","variable.height"]}}}
            """);
        val appearance = new ParticleAppearance(effect, 2, 1);
        for (val axis : new ParticleMath.Scalar[]{appearance.width, appearance.height}) {
            assertEquals(.5f, axis.at(.5f, 0, 1, 0));
            assertEquals(.25f, axis.at(.5f, 0, 2, 1));
        }
    }

    @Test
    void dynamicFlipbookCanStepBackwardsInsideTheImage() {
        val sheet = ParticleAppearance.Sheet.read(json("""
            {"texture_width":32,"texture_height":8,"flipbook":{"base_UV":["24-v.particle_age",0],
             "size_UV":[8,8],"step_UV":[-8,0],"max_frame":4}}
            """));
        assertEquals(.75f, sheet.u(0, 0, 0, 1, 0));
        assertEquals(0, sheet.u(3, 1, 0, 1, 0));
    }

    @Test
    void tangentFollowsTheClampedPath() {
        val input = burst();
        input.getAsJsonObject("minecraft:particle_motion_parametric")
            .add("relative_position", JsonParser.parseString("[200,\"v.particle_age\",0]"));
        val emitter = new ParticleEmitter(input);
        val p = new Vector3f();
        val v = new Vector3f();
        emitter.path.sample(.5f, .5f, emitter.seeds[0], p, v, true);
        assertEquals(128, p.x);
        assertTrue(v.equals(new Vector3f(0, 1, 0), .001f), v::toString);
    }

    @Test
    void atlasOriginsCanDependOnAgeButStayInsideTheTexture() {
        val sheet = ParticleAppearance.Sheet.read(json("""
            {"texture_width":32,"texture_height":16,"uv_size":[8,8],
             "uv":["math.mod(math.floor(v.particle_age*8),4)*8","math.floor(v.particle_age*2)*8"]}
            """));
        for (int i = 0; i < 8; i++) {
            float age = i / 8f;
            assertEquals(i % 4 / 4f, sheet.u(0, age, age, 1, 0));
            assertEquals(i / 4 / 2f, sheet.v(0, age, age, 1, 0));
        }
        assertEquals(0.5f, sheet.v(0, 2, 2, 1, 0));
    }

    @Test
    void directionalBillboardsKeepTheirProjectedAxisAndHandleParallelOrMissingTangents() {
        val facing = new ParticleFacing(json("{\"facing_camera_mode\":\"lookat_direction\"}"));
        val view = new Quaternionf();
        val eye = facing.eye(new Matrix4f().translate(0, 0, -3), view);
        assertEquals(3f, eye.z);
        val matrix = new Matrix4f();
        facing.orient(matrix, eye, view, 0, 0, 0, 0, 2, 0);
        assertTrue(matrix.transformDirection(new Vector3f(1, 0, 0)).equals(new Vector3f(0, 1, 0), 1e-5f));
        for (int axis = 0; axis < 3; axis++) {
            val vector = new Vector3f().setComponent(axis, 1);
            facing.orient(matrix.identity(), vector, view, 0, 0, 0, vector.x, vector.y, vector.z);
            assertTrue(matrix.isFinite());
            assertEquals(1, matrix.determinant(), 0.0001);
            facing.orient(matrix.identity(), vector, view, 0, 0, 0, 0, 0, 0);
            assertTrue(matrix.isFinite());
        }
    }
}
