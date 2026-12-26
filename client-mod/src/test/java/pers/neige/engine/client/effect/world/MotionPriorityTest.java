package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import static org.junit.jupiter.api.Assertions.*;

class MotionPriorityTest {
    private static JsonObject data(String fields) {
        return JsonParser.parseString("{\"bones\":{\"arm\":{" + fields + "}}}").getAsJsonObject();
    }

    private static AnimationClip clip(String fields) {
        return AnimationClip.parse(data(fields));
    }

    private static AnimationClip rotate(int angle) {
        return clip("\"rotation\":[0,0," + angle + "]");
    }

    private static PlayerMotion motion(int version, Map<String, AnimationClip> clips) {
        val data = new JsonObject();
        data.addProperty("version", version);
        return new PlayerMotion(PlayerMotion.read(data, clips, new HashSet<>()));
    }

    private static ModelPose pose(AnimationClip clip, BoneBlend blend, PlayerMotion motion, float age) {
        return new ModelPose(clip, 0, blend, Set.of(), "base", Map.of(), 0, 0).withMotion(motion.sample(age));
    }

    private static void check(ModelPose pose, float x, float zDegrees, float scale) {
        val expected = new Matrix4f().translate(x, 0, 0).rotateZ((float) Math.toRadians(zDegrees)).scale(scale);
        val matrix = new Matrix4f();
        new ModelTransforms().joint(matrix, "arm", new Vector3f(), new Vector3f(), pose, pose.context(), 0, false);
        assertTrue(expected.equals(matrix, .0001f), () -> "expected\n" + expected + "actual\n" + matrix);
    }

    @Test void explicitZeroCancelsHairMotionOnlyInVersionTwo() {
        val layers = Map.of("pre_parallel0", rotate(30));
        check(pose(rotate(0), null, motion(1, layers), 1), 0, 30, 1);
        check(pose(rotate(0), null, motion(2, layers), 1), 0, 0, 1);
        check(pose(clip(""), null, motion(2, layers), 1), 0, 30, 1);
        check(pose(clip("\"rotation\":[0,0,\"q.anim_time * 20\"]"), null, motion(2, layers), 1), 0, 0, 1);
    }

    @Test void lowTracksFillEachHoleOnceAndInvalidDataLeavesItOpen() {
        val layers = motion(2, Map.of(
            "pre_parallel0", clip("\"position\":[1,0,0],\"rotation\":[0,0,10],\"scale\":2"),
            "pre_parallel5", rotate(40), "pre_parallel7", clip("\"position\":[3,0,0]")));
        val warnings = new ArrayList<String>();
        val base = AnimationClip.parse(data("\"rotation\":[],\"scale\":1"), warnings::add);
        assertEquals(1, warnings.size());
        check(pose(base, null, layers, 1), 3, 40, 1);
        check(pose(clip("\"position\":0"), null, layers, 1), 0, 40, 2);
        check(pose(null, null, layers, 1), 3, 40, 2);
    }

    @Test void highRotationAddsButPositionAndScaleReplace() {
        val layers = motion(2, Map.of(
            "parallel0", clip("\"position\":[7,0,0],\"rotation\":[0,0,30],\"scale\":3"),
            "parallel7", clip("\"rotation\":[0,0,-10],\"scale\":1")));
        val base = clip("\"position\":[2,0,0],\"rotation\":[0,0,10],\"scale\":2");
        check(pose(base, null, layers, 10), 7, 30, 1);
    }

    @Test void handTransitionsHaveOneWeightPerChannelIncludingSparseDestinations() {
        val base = clip("\"position\":[2,0,0],\"scale\":2");
        val layers = motion(2, Map.of(
            "use_mainhand:bow", clip("\"position\":[6,0,0],\"rotation\":[0,0,40]"),
            "use_offhand", clip("\"scale\":4,\"rotation\":[0,0,40]")));
        layers.update(0, true, "use_mainhand:bow", "", -1, null, null);
        check(pose(base, null, layers, 1), 4, 20, 2);
        layers.update(2, true, "use_offhand", "", -1, null, null);
        check(pose(base, null, layers, 2), 6, 40, 2);
        check(pose(base, null, layers, 3), 4, 40, 3);
        check(pose(base, null, layers, 4), 2, 40, 4);
        layers.update(4, false, "", "", -1, null, null);
        check(pose(base, null, layers, 5), 2, 20, 3);
        check(pose(base, null, layers, 6), 2, 0, 2);
    }

    @Test void rotationCrossesSeamByTheShortArc() {
        val layers = motion(2, Map.of("use_mainhand", rotate(-179), "use_offhand", rotate(179)));
        layers.update(0, true, "use_mainhand", "", -1, null, null);
        check(pose(rotate(179), null, layers, 1), 0, 180, 1);
        layers.update(2, true, "use_offhand", "", -1, null, null);
        check(pose(rotate(0), null, layers, 3), 0, 180, 1);
    }

    @Test void interruptedBaseBlendKeepsLiveFallbackWeightOnAllChannels() {
        val layers = motion(2, Map.of("pre_parallel1", clip("\"position\":[4,0,0],\"rotation\":[0,0,30],\"scale\":3")));
        val missing = AnimationClip.parse(new JsonObject());
        val reset = clip("\"position\":0,\"rotation\":0,\"scale\":1");
        val entering = new BoneBlend(BoneBlend.capture(missing, 0, null), .5f);
        val leaving = new BoneBlend(BoneBlend.capture(reset, 0, null), .5f);
        check(pose(reset, entering, layers, 5), 2, 15, 2);
        check(pose(missing, leaving, layers, 5), 2, 15, 2);
        val interrupted = new BoneBlend(BoneBlend.capture(reset, 0, entering), .5f);
        check(pose(missing, interrupted, layers, 5), 3, 22.5f, 2.5f);
        val again = new BoneBlend(BoneBlend.capture(missing, 0, interrupted), .5f);
        check(pose(reset, again, layers, 5), 1.5f, 11.25f, 1.75f);
    }

    @Test void interruptedBlendAtSeamKeepsAuthoredAngleSeparateFromRest() {
        val layers = motion(2, Map.of("pre_parallel1", rotate(179)));
        val missing = clip("");
        val entering = new BoneBlend(BoneBlend.capture(missing, 0, null), .5f);
        check(pose(rotate(-179), entering, layers, 5), 0, 180, 1);
        val interrupted = new BoneBlend(BoneBlend.capture(rotate(-179), 0, entering), .5f);
        check(pose(missing, interrupted, layers, 5), 0, 179.5f, 1);
    }
}
