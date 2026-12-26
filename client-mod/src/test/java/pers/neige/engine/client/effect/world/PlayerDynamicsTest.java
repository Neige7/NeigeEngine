package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.world.blockbench.BlockbenchProject;

import static org.junit.jupiter.api.Assertions.*;

class PlayerDynamicsTest {
    private static final String SETTINGS = """
        {"frequency":2,"damping":0.45,"min":[-6,-5,-4],"max":[3,5,4],
        "forward":[1,0,0],"right":[0,1,0],"up":[0,0,1],"turn":[0,0.01,0],"pitch":[0,0,0.01]}
        """.strip();

    private static JsonObject json(String input) {
        return JsonParser.parseString(input).getAsJsonObject();
    }

    private static String section(String settings) {
        return "{\"version\":1,\"bones\":{\"tip\":" + settings + "}}";
    }

    private static PlayerDynamics.Profile profile() {
        return PlayerDynamics.read(json(section(SETTINGS)), Set.of("tip"));
    }

    private static Vector3f angles(PlayerDynamics.Frame frame) {
        var output = new Vector3f();
        frame.angles("tip", output);
        return output;
    }

    private static void move(PlayerDynamics actor, int tick, double z) {
        actor.tick(17, tick, 0, 0, z, 0, 0, -1, false);
    }

    private static void cleared(PlayerDynamics actor) {
        assertTrue(actor.describe().get("reset").getAsBoolean());
        for (float t : new float[]{0, .5f, 1}) assertEquals(new Vector3f(), angles(actor.frame(t)));
    }

    @Test void validatesSkeletonAndCompilesOnlyMovingAxes() {
        var data = json(section(SETTINGS));
        var bones = data.getAsJsonObject("bones");
        var tip = bones.getAsJsonObject("tip");
        tip.add("max", JsonParser.parseString("[0,0,1]"));
        tip.add("min", JsonParser.parseString("[0,0,0]"));
        assertEquals(1, PlayerDynamics.read(data, Set.of("tip")).axes().size());
        assertThrows(IllegalArgumentException.class, () -> PlayerDynamics.read(data, Set.of("other")));
        for (int i = 1; i < 32; i++) bones.add("tip" + i, json(SETTINGS));
        assertEquals(94, PlayerDynamics.read(data, bones.keySet()).axes().size());
        bones.add("extra", tip);
        assertThrows(IllegalArgumentException.class, () -> PlayerDynamics.read(data, bones.keySet()));
    }

    @Test void rejectsUnknownPropertiesInvalidLimitsAndInactiveJointsAtomically() {
        var valid = section(SETTINGS);
        for (var bad : List.of("{}", "{\"version\":1,\"bones\":{}}", valid.replace("version", "schema"),
            valid.replace("version\":1", "version\":1.00000001"), valid.replace("version\":1", "version\":\"1\""),
            valid.replace("frequency\":2", "frequency\":8.0000001"), valid.replace("frequency\":2", "frequency\":0"),
            valid.replace("damping\":0.45", "damping\":1e1000"), valid.replace("damping\":0.45", "damping\":true"),
            valid.replace("forward", "unknown"), valid.replace("[1,0,0]", "[1,0]"),
            valid.replace("[1,0,0]", "[1,0,33]"), valid.replace("[3,5,4]", "[-1,5,4]"),
            valid.replace("[-6,-5,-4]", "[1,0,0]"), valid.replace("[3,5,4]", "[90.1,0,0]"),
            valid.replace("\"up\":", "\"response\":4.5,\"up\":"),
            valid.replace("\"up\":", "\"response\":null,\"up\":"),
            valid.replace("\"tip\":", "\"broken\":{},\"tip\":"),
            section(SETTINGS.substring(0, SETTINGS.indexOf(",\n")) + "}"))) {
            assertThrows(IllegalArgumentException.class,
                () -> PlayerDynamics.read(json(bad), Set.of("tip", "broken")), bad);
        }
    }

    @Test void findsRepeatedNamesInTheSourceEvenIfTheJsonTreeDiscardedThem() {
        String key = "\"" + PlayerDynamics.KEY + "\":";
        String file = "{\"animations\":{\"idle\":{\"bones\":{}}}," + key + section(SETTINGS) + "}";
        assertEquals(3, PlayerDynamics.read(file, json(file), Set.of("tip")).axes().size());
        for (var bad : List.of(file.replace(key, key + "{}," + key),
            file.replace("\"tip\":", "\"tip\":{},\"tip\":"),
            file.replace("\"damping\":", "\"damping\":0,\"damping\":"),
            file.replace("\"version\":", "\"version\":3,\"version\":"))) {
            var failure = assertThrows(IllegalArgumentException.class,
                () -> PlayerDynamics.read(bad, json(bad), Set.of("tip")));
            assertTrue(failure.getMessage().contains("duplicate"));
        }
    }

    @Test void identicalSnapshotsAtSharedInstantsFromFiveToTwoHundredFortyFps() {
        var profile = profile();
        var sparse = new PlayerDynamics(profile);
        var dense = new PlayerDynamics(profile);
        for (int i = 0; i < 600; i++) {
            double z = Math.min(80, i) * .12;
            move(sparse, i, z);
            move(dense, i, z);
            for (int frame = 0; frame < 12; frame++) {
                float t = frame / 12f;
                var sample = angles(dense.frame(t));
                assertEquals(sample, angles(dense.frame(t)));
                if (i % 4 == 0 && frame == 0) assertEquals(sample, angles(sparse.frame(t)));
            }
        }
        assertTrue(angles(dense.frame(1)).length() < 1e-6f);
    }

    @Test void stopsReboundThenSettleAndCannotLeakToAnotherActorOrQueuedDraw() {
        var profile = profile();
        var left = new PlayerDynamics(profile);
        var right = new PlayerDynamics(profile);
        for (int i = 0; i <= 40; i++) {
            move(left, i, .1 * i);
            move(right, i, -.1 * i);
        }
        var old = left.frame(1);
        var saved = angles(old);
        assertEquals(2, saved.x, .001);
        assertEquals(-2, angles(right.frame(1)).x, .001);
        move(left, 40, 50);
        assertEquals(saved, angles(left.frame(1)));
        boolean reversed = false;
        for (int i = 41; i < 105; i++) {
            move(left, i, 4);
            reversed |= angles(left.frame(1)).x < -.05;
        }
        assertTrue(reversed);
        assertTrue(angles(left.frame(1)).length() < .0001);
        left.reset();
        cleared(left);
        assertEquals(saved, angles(old));
        assertEquals(-2, angles(right.frame(1)).x, .001);
    }

    @Test void hardStopsRemainExactAndDoNotBuildUpVelocity() {
        var actor = new PlayerDynamics(profile());
        for (int i = 0; i < 80; i++) move(actor, i, i);
        for (int i = 0; i <= 10000; i++) assertEquals(3f, angles(actor.frame(i / 10000f)).x);
        move(actor, 80, 78);
        assertTrue(angles(actor.frame(1)).x < 3);
        for (int i = 81; i < 160; i++) move(actor, i, 158 - i);
        assertEquals(-6, angles(actor.frame(1)).x);
        assertEquals(angles(actor.frame(0)), angles(actor.frame(Float.NaN)));
        assertEquals(angles(actor.frame(1)), angles(actor.frame(2)));
    }

    @Test void realAxesUseActorSpaceWithWrappedYawAndPitch() {
        var actor = new PlayerDynamics(profile());
        actor.tick(1, 0, 0, 0, 0, 90, 0, -1, false);
        for (int i = 1; i <= 40; i++) actor.tick(1, i, -.1*i, .05*i, -.15*i, 90, 0, -1, false);
        assertTrue(angles(actor.frame(1)).equals(new Vector3f(2, 3, 1), .001f));
        actor.reset();
        actor.tick(1, 5, 0, 0, 0, 179, 0, -1, false);
        actor.tick(1, 6, 0, 0, 0, -179, -2, -1, false);
        var result = angles(actor.frame(1));
        assertTrue(result.y > 0 && result.y < .4f);
        assertEquals(-result.y, result.z);
    }

    @Test void discontinuitiesDiscardBothEndpointsAndReseedTheNextTick() {
        var actor = new PlayerDynamics(profile());
        for (int i = 0; i < 8; i++) {
            actor.reset();
            move(actor, 3, 0);
            move(actor, 4, .1);
            assertTrue(angles(actor.frame(1)).x > 0);
            switch (i) {
                case 0 -> move(actor, 5, 8.11);
                case 1 -> move(actor, 6, .2);
                case 2 -> move(actor, 2, .2);
                case 3 -> actor.tick(18, 5, 0, 0, .2, 0, 0, -1, false);
                case 4 -> actor.tick(17, 5, 0, 0, .2, 0, 0, 200, false);
                case 5 -> actor.tick(17, 5, 0, 0, .2, 0, 0, -1, true);
                case 6 -> move(actor, 5, Double.NaN);
                case 7 -> actor.tick(17, 5, 0, 0, .2, Float.POSITIVE_INFINITY, 0, -1, false);
            }
            cleared(actor);
        }
        move(actor, 6, 10);
        cleared(actor);
        move(actor, 7, 10);
        assertEquals(new Vector3f(), angles(actor.frame(1)));
    }

    @Test void rotationFollowsAnimatedLocalAxesWithTheSamePivotScaleAndLayer() {
        var actor = new PlayerDynamics(profile());
        for (int i = 0; i <= 40; i++) move(actor, i, .1 * i);
        var frame = actor.frame(.5f);
        var clip = AnimationClip.parse(json("""
            {"bones":{"tip":{"rotation":[0,0,70],"scale":[2,1,1]}}}
            """));
        var layer = new ModelPose(clip, 0, null, Set.of(), "own", Map.of(), 0, 0).withMotion(List.of(), frame);
        var model = new ModelPose(null, 0, null, Set.of(), "base", Map.of("tip", layer), 0, 0)
            .withMotion(List.of(), frame);
        var pivot = new Vector3f(1, 2, 3);
        var rest = new Vector3f(0, 15, 0);
        var expected = new Matrix4f().translate(pivot).rotateZ((float) Math.toRadians(70))
            .rotateY((float) Math.toRadians(15)).rotateX((float) Math.toRadians(angles(frame).x))
            .scale(2, 1, 1).translate(-1, -2, -3);
        var transforms = new ModelTransforms();
        for (boolean global : List.of(false, true)) {
            for (int pass = 0; pass < 4; pass++) {
                var matrix = new Matrix4f();
                transforms.joint(matrix, "tip", pivot, rest, model.at("tip", model), null, 0, global);
                assertTrue(matrix.equals(expected, .00001f));
                assertTrue(matrix.transformPosition(new Vector3f(pivot)).equals(pivot, .00001f));
                transforms.joint(matrix.identity(), "other", pivot, new Vector3f(), model, null, 0, global);
                assertTrue(matrix.equals(new Matrix4f(), .00001f));
            }
        }
    }

    @Test void skinPaletteAndGlobalTracksUseTheSameFrozenFrame() throws IOException {
        BlockbenchProject project;
        try (var stream = getClass().getResourceAsStream("/assets/neigeengine/models/aurora.bbmodel")) {
            project = new BlockbenchProject(stream.readAllBytes(), "test:aurora.bbmodel", "", p -> fail(), 16, 16);
        }
        var skin = project.skins.get("skeleton");
        var mesh = project.joints.stream().filter(j -> j.name().equals("skeleton")).findFirst().orElseThrow().faces();
        var data = json(section(SETTINGS));
        var bones = data.getAsJsonObject("bones");
        bones.remove("tip");
        for (var name : List.of("root", "ring", "tip_flex")) bones.add(name, json(SETTINGS));
        var actor = new PlayerDynamics(PlayerDynamics.read(data, bones.keySet()));
        for (int i = 0; i <= 40; i++) move(actor, i, .1 * i);
        var frame = actor.frame(1);
        var base = new ModelPose(null, 0, null, Set.of(), "", Map.of(), 0, 0);
        var pose = base.withMotion(List.of(), frame);
        var transforms = new ModelTransforms();
        var deformed = transforms.skin(skin, mesh, pose, pose, null, 0).clone();
        assertFalse(java.util.Arrays.equals(mesh, deformed));
        actor.reset();
        assertArrayEquals(mesh, transforms.skin(skin, mesh, base, base, null, 0), .0001f);
        assertArrayEquals(deformed, transforms.skin(skin, mesh, pose, pose, null, 0));

        var clip = project.clips.get("spin");
        assertTrue(clip.bones().get("ring").rotation().global());
        var moving = new ModelPose(clip, .5f, null, Set.of(), "", Map.of(), 0, 0).withMotion(List.of(), frame);
        var matrix = new Matrix4f();
        transforms.joint(matrix, "root", new Vector3f(), new Vector3f(), moving, null, 0, true);
        transforms.joint(matrix, "ring", new Vector3f(), new Vector3f(), moving, null, 1, true);
        // The global rotation cancels the parent orientation, but keeps the root's vertical animation.
        var expected = new Matrix4f().translate(0, 1, 0).rotateX((float) Math.toRadians(182));
        assertTrue(matrix.equals(expected, .0001f), matrix::toString);
    }
}
