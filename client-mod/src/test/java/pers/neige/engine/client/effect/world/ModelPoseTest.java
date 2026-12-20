package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.network.LayerCommand;
import static org.junit.jupiter.api.Assertions.*;

class ModelPoseTest {
    @Test
    void layerOnlyAffectsTheSelectedSubtree() {
        val idle = new AnimationClip(2, true, Map.of());
        val attack = new AnimationClip(1, false, Map.of());
        val hidden = Set.of("sleeve");
        val arm = new ModelPose(attack, 0.4f, null, hidden, "slash", Map.of(), 77, 12);
        val hand = new ModelPose(idle, 0.2f, null, hidden, "grip", Map.of(), 77, 12);
        val root = new ModelPose(idle, 0.6f, null, hidden, "idle", Map.of("arm", arm, "hand", hand), 77, 12);
        val body = root.at("body", root);
        val upper = root.at("arm", body);
        assertSame(arm, root.at("elbow", upper));
        assertSame(idle, root.at("leg", body).clip());
        assertSame(attack, upper.clip());
        assertTrue(upper.hidden().contains("sleeve"));
        assertSame(hand, root.at("hand", upper));
        assertEquals(0.6f, body.time());
    }

    @Test
    void interruptedLayerCapturesCurrentPoseAndExpiresInGameTicks() {
        val clip = AnimationClip.parse(com.google.gson.JsonParser.parseString(
            "{\"animation_length\":1,\"bones\":{\"arm\":{\"rotation\":[0,80,0]}}}").getAsJsonObject());
        val rest = new AnimationClip(1, false, Map.of());
        val old = new ModelPose(rest, 0, null, Set.of(), "idle", Map.of(), 0, 0);
        val command = new LayerCommand("arm", "slash", 4, 2, 10);
        val layer = new AnimationLayer(command, clip, 12, true, old);
        val current = layer.sample(14, 0, Set.of(), 0, 0);
        assertEquals(0.2f, current.time());
        assertEquals(0.5f, current.blend().weight());
        val next = new AnimationLayer(new LayerCommand("arm", "idle", 4, 1, 0), rest, 14, false, current);
        assertEquals(40, next.sample(14, 0, Set.of(), 0, 0).blend().source("arm").rotation().y);
        assertNull(next.sample(18, 0, Set.of(), 0, 0).blend());
        assertFalse(layer.expired(21));
        assertTrue(layer.expired(22));
        assertFalse(next.expired(500));
    }

    @Test
    void layerEventsFollowTheClockAndDoNotReplayOnRefresh() {
        val clip = new AnimationClip(0.1f, true, Map.of(), List.of(new AnimationClip.Cue(0, "sound", "chime", "")));
        val layer = new AnimationLayer(new LayerCommand("arm", "hit", 0, 2, 0), clip, 100, true, null);
        val cues = new ArrayList<AnimationClip.Cue>();
        layer.advance(100, cues::add);
        layer.refresh(clip);
        layer.advance(100, cues::add);
        assertEquals(1, cues.size());
        layer.advance(102, cues::add);
        assertEquals(3, cues.size());
    }
}
