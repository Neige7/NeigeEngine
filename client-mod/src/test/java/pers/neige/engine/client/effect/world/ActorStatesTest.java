package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.world.ActorStates.Surface.*;

import com.google.gson.JsonObject;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;

class ActorStatesTest {
    private static final @NonNull NbtCompound CLIPS = NbtCompound.fromMap(Map.of(
        "jump", "up", "fall", "down", "land", "touch", "climb", "ladder", "heal", "restore"));

    private static @NonNull JsonObject describe(@NonNull ActorStates actor) {
        val result = new JsonObject();
        actor.describe(result);
        return result;
    }

    @Test
    void mainAndLayersReadTheSameTransitionWithoutConsumingOrRestartingIt() {
        val actor = new ActorStates();
        val arm = new NbtCompound().putString("jump", "wave");
        actor.sample(1, 0, GROUND, 5, 10, 20);
        actor.sample(1, 1, AIR, 5, 10, 20);
        actor.sample(1, 2, AIR, 5.4, 10, 20);
        for (int frame = 0; frame < 12; frame++) {
            actor.sample(1, 2, GROUND, 5, 20, 20);
            assertEquals("wave", actor.choose(arm, false));
            assertEquals("up", actor.choose(CLIPS, true));
        }
        actor.sample(1, 3, AIR, 5.7, 10, 20);
        assertEquals("up", actor.choose(CLIPS, true));
        actor.sample(1, 4, AIR, 5.5, 10, 20);
        assertEquals("down", actor.choose(CLIPS, true));
        assertNull(actor.choose(arm, false));
        actor.sample(1, 5, AIR, 5.5, 10, 20);
        assertEquals("down", actor.choose(CLIPS, true));
        for (int tick = 6; tick < 12; tick++) {
            actor.sample(1, tick, GROUND, 5, 10, 20);
            assertEquals("touch", actor.choose(CLIPS, true));
        }
        actor.sample(1, 12, GROUND, 5, 10, 20);
        assertNull(actor.choose(CLIPS, true));
        val data = describe(actor);
        assertEquals("up", data.getAsJsonObject("state-history").get("jump").getAsString());
        val counts = data.getAsJsonObject("state-counts");
        for (val key : new String[]{"jump", "fall", "land"}) assertEquals(1, counts.get(key).getAsInt());
        assertEquals(0, counts.get("heal").getAsInt());
    }

    @Test
    void longAscentReleasesJumpAndTheNextTakeoffTriggersAgain() {
        val actor = new ActorStates();
        actor.sample(1, 0, GROUND, 0, 10, 20);
        for (int tick = 1; tick <= 9; tick++) {
            actor.sample(1, tick, AIR, tick, 10, 20);
            assertEquals(tick <= 6 ? "up" : null, actor.choose(CLIPS, true));
        }
        actor.sample(1, 10, GROUND, 0, 10, 20);
        assertEquals("touch", actor.choose(CLIPS, true));
        actor.sample(1, 11, AIR, 0.4, 10, 20);
        assertEquals("up", actor.choose(CLIPS, true));
        assertEquals(2, describe(actor).getAsJsonObject("state-counts").get("jump").getAsInt());
    }

    @Test
    void healthRequiresContinuousSamplesOfOneLivingTargetAndStableMaximum() {
        val actor = new ActorStates();
        actor.sample(1, 0, GROUND, 5, 10, 20);
        actor.sample(1, 1, GROUND, 5, 25, 30);
        actor.sample(1, 3, GROUND, 5, 26, 30);
        actor.sample(2, 4, GROUND, 5, 28, 30);
        actor.sample(2, 5, GROUND, 5, 0, 30);
        actor.sample(2, 6, GROUND, 5, 10, 30);
        actor.reset();
        actor.sample(2, 7, GROUND, 5, 15, 30);
        assertEquals(0, describe(actor).getAsJsonObject("state-counts").get("heal").getAsInt());
        for (int tick = 8; tick < 15; tick++) {
            actor.sample(2, tick, CLIMB, 5, tick + 10, 30);
            assertEquals(tick < 14 ? "restore" : "ladder", actor.choose(CLIPS, true));
        }
        val counts = describe(actor).getAsJsonObject("state-counts");
        assertEquals(1, counts.get("heal").getAsInt());
        assertEquals(1, counts.get("climb").getAsInt());
        actor.sample(2, 15, GROUND, 5, 20, 30);
        assertNull(actor.choose(CLIPS, true));
        actor.sample(2, 16, GROUND, 5, 23, 30);
        assertEquals("restore", actor.choose(CLIPS, true));
        actor.sample(2, 17, GROUND, 5, 22, 30);
        assertNull(actor.choose(CLIPS, true));
    }

    @Test
    void legacyStatesFallThroughAndBlockedMovementNeverInventsTakeoffOrLanding() {
        val old = new NbtCompound().putString("idle", "stand").putString("air", "float");
        assertFalse(ActorStates.enabled(old, null));
        assertTrue(ActorStates.enabled(null, new NbtCompound().putCompound("arm",
            new NbtCompound().putCompound("state-clips", CLIPS))));
        val actor = new ActorStates();
        actor.sample(1, 1, AIR, 3, 10, 20);
        assertNull(actor.choose(CLIPS, true));
        actor.sample(1, 2, BLOCKED, 4, 10, 20);
        actor.sample(1, 3, GROUND, 1, 10, 20);
        assertNull(actor.choose(CLIPS, true));
        actor.sample(1, 4, AIR, 0.9, 10, 20);
        assertNull(actor.choose(old, true));
        assertEquals("down", actor.choose(CLIPS, false));
        assertEquals(0, describe(actor).getAsJsonObject("state-history").size());
    }
}
