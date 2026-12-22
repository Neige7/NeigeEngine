package pers.neige.engine.client.effect;

import com.google.gson.JsonParser;
import lombok.val;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BedrockChannelTest {
    @Test
    void visibilityIsDiscreteAndLeavesTransformsUntouched() {
        val clip = AnimationClip.parse(JsonParser.parseString("""
            {"animation_length":1,"bones":{"a":{"visible":{"0.4":true,"0.2":false}},"b":{"visible":false}}}
            """).getAsJsonObject());
        assertTrue(clip.visible("a", Math.nextDown(0.2f)));
        assertFalse(clip.visible("a", 0.2f));
        assertFalse(clip.visible("a", Math.nextDown(0.4f)));
        assertTrue(clip.visible("a", 0.4f));
        assertFalse(clip.visible("b", 1));
        assertTrue(clip.visible("c", 1));
        assertEquals(new Vector3f(1), sample(clip.bones().get("a").scale(), 0.25f));
        for (String bad : new String[]{"{}", "1", "{\"0\":1}", "{\"0\":false,\"0.0\":true}"}) {
            assertThrows(IllegalArgumentException.class, () -> AnimationClip.Visibility.read(JsonParser.parseString(bad)));
        }
    }

    private static Vector3f sample(AnimationClip.Track track, float time) {
        val position = new Vector3f();
        track.sample(time, position);
        return position;
    }

    @Test
    void approachesPreAndUsesPostAtTheTimestamp() {
        val track = AnimationClip.track(JsonParser.parseString("""
            {"3": {"pre": 14}, "1": {"pre": -1, "post": 0},
             "2": {"pre": [2, 4, 6], "post": [10, 8, 6]}}
            """), 0);
        assertEquals(new Vector3f(-1), sample(track, 0));
        assertEquals(new Vector3f(0), sample(track, 1));
        assertEquals(new Vector3f(1, 2, 3), sample(track, 1.5f));
        assertEquals(new Vector3f(10, 8, 6), sample(track, 2));
        assertEquals(new Vector3f(12, 11, 10), sample(track, 2.5f));
        assertEquals(new Vector3f(14), sample(track, 4));
        assertEquals(new Vector3f(1, 2, 3), sample(track, 1.5f));
    }

    @Test
    void stepHoldsUntilNextKeyAndSingleFramesCanJump() {
        val track = AnimationClip.track(JsonParser.parseString("""
            {"0": 2, "1": {"post": 6, "lerp_mode": "step"}, "2": 12}
            """), 0);
        assertEquals(new Vector3f(4), sample(track, 0.5f));
        assertEquals(new Vector3f(6), sample(track, Math.nextDown(2f)));
        assertEquals(new Vector3f(12), sample(track, 2));
        val single = AnimationClip.track(JsonParser.parseString("{\"1\":{\"pre\":2,\"post\":3}}"), 0);
        assertEquals(new Vector3f(2), sample(single, 0.5f));
        assertEquals(new Vector3f(3), sample(single, 1));
    }

    @Test
    void cubicSegmentsUseAdjacentPointsAndStopTangentsAtJumps() {
        val curve = AnimationClip.track(JsonParser.parseString("""
            {"0": 0, "1": {"post": 4, "lerp_mode": "catmullrom"}, "2": 4, "3": 0}
            """), 0);
        assertEquals(new Vector3f(2), sample(curve, 0.5f));
        assertEquals(new Vector3f(4.5f), sample(curve, 1.5f));
        assertEquals(new Vector3f(2), sample(curve, 2.5f));
        val jump = AnimationClip.track(JsonParser.parseString("""
            {"0": 200, "1": {"pre": 100, "post": 0, "lerp_mode": "catmullrom"},
             "3": {"pre": 4, "post": -100}, "4": -200}
            """), 0);
        assertEquals(new Vector3f(2), sample(jump, 2));
        assertEquals(new Vector3f(-100), sample(jump, 3));
    }

    @Test
    void preservesNumericTracksAndRejectsAmbiguousOrUnsupportedValues() {
        val plain = AnimationClip.track(JsonParser.parseString("{\"0\":0,\"1\":1}"), 0);
        assertNull(plain.incoming());
        assertNull(plain.modes());
        for (String json : new String[]{"{\"0\":1,\"-0.0\":2}", "{\"1\":{},\"2\":3}",
            "{\"0\":{\"post\":1,\"lerp_mode\":\"unknown\"}}", "{\"1\":{\"pre\":\"query.typo\",\"post\":4}}"}) {
            assertThrows(IllegalArgumentException.class, () -> AnimationClip.track(JsonParser.parseString(json), 0));
        }
    }

    @Test void splitFramesKeepExpressionsAndDoNotConsumeTheNextFloat() {
        val track = AnimationClip.track(JsonParser.parseString("""
            {"0":0,"1":{"pre":"query.anim_time + q.key_frame_lerp_time","post":"4+q.anim_time"},
             "1.0000001":8}
            """), 0);
        assertEquals(new Vector3f(.5f), sample(track, .5f));
        assertEquals(new Vector3f(5), sample(track, 1));
        assertEquals(new Vector3f(8), sample(track, Math.nextUp(1f)));
        val preOnly = AnimationClip.track(JsonParser.parseString("""
            {"1":{"pre":"q.anim_time","post":4}}
            """), 0);
        assertEquals(new Vector3f(.5f), sample(preOnly, .5f));
        val step = AnimationClip.track(JsonParser.parseString("""
            {"0":{"post":"q.anim_time+1","lerp_mode":"step"},"1":5}
            """), 0);
        assertEquals(new Vector3f(1.5f), sample(step, .5f));
    }

    @Test void visibilityExtendsInferredDurationAndInvalidFlagsOnlyAffectTheirChannel() {
        val warnings = new java.util.ArrayList<String>();
        val clip = AnimationClip.parse(JsonParser.parseString("""
            {"bones":{"a":{"visible":{"0":false,"2":true}},"b":{"visible":1,"scale":3}}}
            """).getAsJsonObject(), warnings::add);
        assertEquals(2, clip.duration());
        assertEquals(java.util.List.of("b.visible"), warnings);
        assertEquals(new Vector3f(3), sample(clip.bones().get("b").scale(), 1));
        assertTrue(clip.visible("b", 1));
    }
}
