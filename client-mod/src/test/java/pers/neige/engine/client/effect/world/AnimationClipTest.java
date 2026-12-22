package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.val;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockAnimationCommand;
import static org.junit.jupiter.api.Assertions.*;

class AnimationClipTest {
    @Test
    void blockActionsSelectRealCrystalClipsAndReplayTheOpeningCueOnce() throws IOException {
        val path = "/assets/neigeengine/animations/crystal.animation.json";
        try (val input = getClass().getResourceAsStream(path)) {
            assertNotNull(input);
            val animations = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("animations");
            val preset = new NbtCompound().putString("clip", "spin");
            val reset = BlockAnimationCommand.parse("reset 10 65 20");
            assertEquals("", reset.clipOrDefault(new NbtCompound()));
            assertEquals("spin", reset.clipOrDefault(preset));
            assertNotNull(AnimationClip.parse(animations.getAsJsonObject(reset.clipOrDefault(preset))));
            val play = BlockAnimationCommand.parse("play 10 65 20 orbit");
            val orbit = AnimationClip.parse(animations.getAsJsonObject(play.clipOrDefault(preset)));
            for (int replay = 0; replay < 2; replay++) {
                val cues = new ArrayList<String>();
                orbit.events(-1, 0, cue -> cues.add(cue.effect()));
                assertEquals(List.of("tip-trail"), cues);
                orbit.events(0, 3, cue -> cues.add(cue.effect()));
                assertEquals(List.of("tip-trail", "chime"), cues);
            }
        }
    }

    @Test
    void transitionsHandleNewAndMissingBonesAndInterruptions() {
        val a = AnimationClip.parse(JsonParser.parseString("""
            {"animation_length":1,"bones":{"body":{"rotation":[0,350,0]},"left":{"scale":2}}}
            """).getAsJsonObject());
        val b = AnimationClip.parse(JsonParser.parseString("""
            {"animation_length":1,"bones":{"body":{"rotation":[0,10,0]},"right":{"position":[6,0,0]}}}
            """).getAsJsonObject());
        val start = BoneBlend.capture(a, 0, null);
        val middle = BoneBlend.capture(b, 0, new BoneBlend(start, 0.5f));
        assertEquals(360f, middle.get("body").rotation().y);
        assertEquals(1.5f, middle.get("left").scale().x);
        assertEquals(3f, middle.get("right").position().x);
        val interrupted = BoneBlend.capture(a, 0, new BoneBlend(middle, 0.5f));
        assertEquals(355f, interrupted.get("body").rotation().y);
        assertEquals(1.5f, interrupted.get("right").position().x);
        assertEquals(350f, start.get("body").rotation().y);
    }

    @Test
    void bakesOnlySpecifiedFacesAndSupportsFlippedUv() {
        val cube = JsonParser.parseString("""
            {"size":[8,4,2],"uv":{"north":{"uv":[8,4],"uv_size":[-8,4]},"up":{"uv":[0,0]}}}
            """).getAsJsonObject();
        val mesh = BedrockModel.bake(cube, 16, 16);
        assertEquals(46, mesh.length);
        assertEquals(-1f, mesh[2]);
        assertEquals(0.5f, mesh[6]);
        assertEquals(0.5f, mesh[7]);
        assertEquals(0f, mesh[11]);
        assertEquals(1f, mesh[24]);
        assertEquals(0.125f, mesh[30]);
        cube.add("uv", JsonParser.parseString("{}"));
        assertThrows(IllegalArgumentException.class, () -> BedrockModel.bake(cube, 16, 16));
    }

    @Test
    void cuesCrossSkippedFramesAndLoopBoundariesExactlyOnce() {
        val json = JsonParser.parseString("""
            {"animation_length":1.0,"loop":true,
             "particle_effects":{"0":{"effect":"glow","locator":"hand"},"1":{"effect":"end"}},
             "sound_effects":{"0.15":[{"effect":"a"},{"effect":"b"}]}}
            """).getAsJsonObject();
        val clip = AnimationClip.parse(json);
        val fired = new java.util.ArrayList<String>();
        java.util.function.Consumer<AnimationClip.Cue> play = cue -> fired.add(cue.effect());
        clip.events(-1, 0, play);
        clip.events(0, 0, play);
        clip.events(0, 3, play);
        clip.events(3, 20, play);
        clip.events(20, 42, play);
        assertEquals(java.util.List.of("glow", "a", "b", "end", "glow", "a", "b", "end", "glow"), fired);
        assertEquals("hand", clip.cues().getFirst().locator());
        fired.clear();
        json.addProperty("loop", false);
        AnimationClip.parse(json).events(-1, 42, play);
        assertEquals(java.util.List.of("glow", "a", "b", "end"), fired);
    }

    @Test
    void rejectsOutOfRangeCueTimes() {
        for (String time : java.util.List.of("1.1", "-1", "Infinity", "NaN")) {
            val data = JsonParser.parseString("""
                {"animation_length":1,"sound_effects":{"%s":{"effect":"a"}}}
                """.formatted(time));
            assertThrows(IllegalArgumentException.class, () -> AnimationClip.parse(data.getAsJsonObject()));
        }
    }

    @Test
    void ordersTimeNumericallyAndSamplesWithoutChangingKeyframes() {
        val track = AnimationClip.track(JsonParser.parseString("{\"10\":[1,4,6],\"2\":[1,2,2]}"), 0);
        val value = new Vector3f();
        track.sample(6, value);
        assertEquals(new Vector3f(1, 3, 4), value);
        track.sample(0, value);
        assertEquals(new Vector3f(1, 2, 2), value);
        track.sample(20, value);
        assertEquals(new Vector3f(1, 4, 6), value);
    }

    @Test
    void supportsUniformScaleAndLoopOrHold() {
        val data = JsonParser.parseString("{\"animation_length\":2,\"bones\":{\"root\":{\"scale\":0.5}}}").getAsJsonObject();
        val clip = AnimationClip.parse(data);
        val value = new Vector3f();
        clip.bones().get("root").scale().sample(0, value);
        assertEquals(new Vector3f(0.5f), value);
        assertEquals(2f, clip.time(5));
        data.addProperty("loop", true);
        assertEquals(1f, AnimationClip.parse(data).time(5));
    }

    @Test
    void rejectsUnknownQueriesAndNonFiniteKeyframes() {
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.track(JsonParser.parseString("\"query.unknown\""), 0));
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.track(JsonParser.parseString("{\"NaN\":1}"), 0));
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.track(JsonParser.parseString("[0,0,1e100]"), 0));
    }
}
