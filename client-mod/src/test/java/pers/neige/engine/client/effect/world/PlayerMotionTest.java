package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;
import static org.junit.jupiter.api.Assertions.*;

class PlayerMotionTest {
    private static AnimationClip.Track track(Vector3f value) {
        return new AnimationClip.Track(new float[]{0}, new Vector3f[]{value});
    }

    private static AnimationClip clip(float x, float roll, float scale) {
        val channels = new AnimationClip.Channels(track(new Vector3f(0, 0, roll)),
            track(new Vector3f(x, 0, 0)), track(new Vector3f(scale)));
        return new AnimationClip(.5f, false, Map.of("arm", channels));
    }

    private static PlayerMotion motion(String json, Map<String, AnimationClip> clips) {
        return new PlayerMotion(PlayerMotion.read(JsonParser.parseString(json).getAsJsonObject(), clips, new HashSet<>()));
    }

    private static Vector3f point(ModelPose pose) {
        val matrix = new Matrix4f();
        new ModelTransforms().joint(matrix, "arm", new Vector3f(), new Vector3f(), pose, null, 0, false);
        return matrix.transformPosition(new Vector3f(1, 0, 0));
    }

    @Test void additiveAndOverrideTracksComposeOnOneBoneAndLeaveBaseUntouched() {
        val base = new ModelPose(clip(2, 0, 1), 0, null, Set.of(), "walk", Map.of(), 0, 0);
        val motion = motion("""
            {"version":1}
            """, Map.of("pre_parallel2", clip(1, 20, 1), "use_mainhand", clip(5, 60, 2),
                "parallel0", clip(2, 30, 3)));
        motion.update(2, true, "use_mainhand", "", -1, null, null);
        val middle = point(base.withMotion(motion.sample(3)));
        assertEquals(6 + 4.5 * Math.cos(Math.toRadians(70)), middle.x, .0001);
        assertEquals(4.5 * Math.sin(Math.toRadians(70)), middle.y, .0001);
        val end = point(base.withMotion(motion.sample(4)));
        assertEquals(7, end.x, .0001);
        assertEquals(6, end.y, .0001);
        assertEquals(new Vector3f(3, 0, 0), point(base));
        assertSame(base, base.withMotion(List.of()));
    }

    @Test void repeatedTickDoesNotReplayCuesButNewSwingRestartsThem() {
        val motion = motion("""
            {"version":1,"timelines":{"swing":{"0.1":["v.count=v.count+10;"],"0":["v.count=v.count+1;"]}}}
            """, Map.of("swing", clip(0, 10, 1)));
        val vars = new Molang.Variables();
        val count = Molang.compile("v.count");
        int[] expected = {1, 1, 11, 12, 12, 22};
        for (int i = 0; i < expected.length; i++) {
            val query = Molang.Query.clock(i / 20f);
            motion.update(i, true, "", "swing", i < 3 ? 25 : 28, query, vars);
            assertEquals(expected[i], count.eval(new Molang.Context(query, vars)));
            assertEquals(expected[i], count.eval(new Molang.Context(query, vars)));
        }
        motion.update(13, true, "", "", -1, Molang.Query.clock(.65f), vars);
        assertTrue(motion.sample(15).isEmpty());
    }

    @Test void exactItemOverridesTypeAndGenericFallback() {
        val arm = clip(0, 10, 1);
        val motion = motion("""
            {"version":1}
            """, Map.of("hold_mainhand$sample:glass_sword", arm, "hold_mainhand:sword", arm,
                "hold_mainhand:charged_crossbow", arm, "swing_hand", arm, "use_offhand:eat", arm));
        assertEquals("hold_mainhand$sample:glass_sword", motion.select("hold_mainhand", "sample:glass_sword", "", false));
        assertEquals("hold_mainhand:sword", motion.select("hold_mainhand", "sample:blue_sword", "", false));
        assertEquals("hold_mainhand:charged_crossbow", motion.select("hold_mainhand", "minecraft:crossbow", "", true));
        assertEquals("use_offhand:eat", motion.select("use_offhand", "sample:pear", "eat", false));
        assertEquals("swing_hand", motion.select("swing", "minecraft:air", "", false));
        assertEquals("", motion.select("hold_offhand", "sample:blue_sword", "", false));
    }

    @Test void rejectsIncompatibleAndExcessiveTimelines() {
        val clips = Map.of("swing", clip(0, 20, 1));
        for (val data : List.of("""
            {"version":3}
            """, """
            {"version":1.5}
            """, """
            {"version":"2"}
            """, """
            {"version":1,"timelines":{"missing":{}}}
            """, """
            {"version":1,"timelines":{"swing":{"0.6":["v.hit=1;"]}}}
            """, """
            {"version":1,"timelines":{"swing":{"0":[%s]}}}
            """.formatted(String.join(",", java.util.Collections.nCopies(33, "\"v.hit=1;\""))))) {
            assertThrows(IllegalArgumentException.class, () -> motion(data, clips));
        }
    }
}
