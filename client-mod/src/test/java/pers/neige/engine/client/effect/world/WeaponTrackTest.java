package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.WeaponActionCommand;

class WeaponTrackTest {
    private static final AnimationClip CLIP = new AnimationClip(.5f, false, Map.of(), List.of(
        new AnimationClip.Cue(0, "particle", "spark", "tip"),
        new AnimationClip.Cue(125000, "sound", "ring", "tip"),
        new AnimationClip.Cue(500000, "particle", "end", "")));
    private static final WeaponActions.Choice DRAW = new WeaponActions.Choice("bow", "draw", CLIP, "");
    private static final WeaponActions.Choice SHOT = new WeaponActions.Choice("bow", "shot", CLIP, "tail");

    private static NbtCompound rule(String hand, String name) {
        return new NbtCompound().putString("model", "guard").putString("hand", hand)
            .putString("strike", name).putString("strike-trail", "blade")
            .putCompound("item-condition", new NbtCompound().putString("material", "DIAMOND_SWORD"));
    }

    @Test void firstPlayableMatchingRuleWinsPerPhaseAndReloadClearsIt() {
        val actions = new WeaponActions();
        actions.load(new NbtCompound()
            .putCompound("malformed", rule("any", "x").putString("rule", "this &&"))
            .putCompound("layer", rule("main", "x").putString("bone", "arm"))
            .putCompound("wrong", rule("off", "left"))
            .putCompound("loop", rule("any", "repeat"))
            .putCompound("invalid", rule("any", "missing"))
            .putCompound("bad-locator", rule("any", "unknown"))
            .putCompound("winner", rule("main", "slash").putString("release", "fire").putString("projectile-trail", "arrow"))
            .putCompound("fallback", rule("any", "other")));
        val selected = actions.select("guard", "strike", "main", item -> true, name -> switch (name) {
            case "repeat" -> new AnimationClip(.25f, true, Map.of());
            case "missing" -> null;
            case "unknown" -> throw new IllegalArgumentException();
            default -> CLIP;
        });
        assertEquals("winner", selected.id());
        assertEquals("blade", selected.trail());
        assertEquals("left", actions.select("guard", "strike", "off", item -> true, name -> CLIP).name());
        assertEquals("arrow", actions.select("guard", "release", "main", item -> true, name -> CLIP).trail());
        assertNull(actions.select("guard", "charge", "main", item -> true, name -> CLIP));
        assertNull(actions.select("guard", "strike", "main", item -> false, name -> CLIP));
        actions.load(null);
        assertFalse(actions.has("guard"));
    }

    @Test void chargeHoldsAtEndAndSamplesNeverReplayEvents() {
        val track = new WeaponTrack();
        track.begin("charge", "main", "minecraft:bow", 10, DRAW, SHOT, null);
        val cues = new ArrayList<String>();
        for (int tick : new int[]{10, 10, 12, 17, 20, 40, 800}) {
            track.advance(tick, cue -> cues.add(cue.effect()));
            for (float partial : new float[]{0, .1f, .8f, 1}) {
                val layers = track.sample(List.of(), tick + partial);
                assertEquals(1, layers.size());
                assertEquals(Math.min(.5f, (tick + partial - 10) / 20), layers.get(0).time());
            }
        }
        assertEquals(List.of("spark", "ring", "end"), cues);
        assertFalse(track.expired(800));
        assertTrue(track.expired(72010));
        assertFalse(track.abandoned(800, true));
        assertFalse(track.abandoned(805, false));
        assertTrue(track.abandoned(806, false));
        track.stop(true);
        assertTrue(track.sample(List.of(), 807).isEmpty());
        track.advance(808, cue -> fail());
        val state = new JsonObject();
        track.describe(state);
        assertEquals(1, state.get("weapon-cancels").getAsInt());
    }

    @Test void releaseOnlyRuleKeepsTheActualItemDecisionUntilReleaseOrCancel() {
        val track = new WeaponTrack();
        assertTrue(track.beginCharge("main", "minecraft:trident", 5, null, SHOT));
        assertTrue(track.charging());
        assertTrue(track.active());
        assertEquals("bow", track.describeRule());
        assertTrue(track.sample(List.of(), 6).isEmpty());
        assertSame(SHOT, track.cachedRelease(new WeaponActionCommand(UUID.randomUUID(), 2, "release",
            "main", "minecraft:trident", UUID.randomUUID())));
        assertNull(track.cachedRelease(new WeaponActionCommand(UUID.randomUUID(), 3, "release",
            "off", "minecraft:trident", UUID.randomUUID())));
        track.stop(true);
        assertFalse(track.charging());
        assertNull(track.cachedRelease(new WeaponActionCommand(UUID.randomUUID(), 4, "release",
            "main", "minecraft:trident", UUID.randomUUID())));
    }

    @Test void staleDrawCannotCacheOtherEquipmentOrReplayAfterReselect() {
        val track = new WeaponTrack();
        val actor = UUID.randomUUID();
        val draw = new WeaponActionCommand(actor, 2, "charge", "main", "minecraft:bow");
        assertFalse(track.accept(draw, "minecraft:crossbow"));
        assertFalse(track.accept(draw, draw.item()));
        assertFalse(track.accept(new WeaponActionCommand(actor, 1, "charge", "main", draw.item()), draw.item()));
        assertTrue(track.accept(new WeaponActionCommand(actor, 3, "charge", "main", draw.item()), draw.item()));
        assertTrue(track.accept(new WeaponActionCommand(actor, 4, "cancel", "main", draw.item()), ""));
    }

    @Test void releaseOnlyChargeExpiresEvenIfTheUseFlagStaysRaised() {
        val track = new WeaponTrack();
        assertFalse(track.expired(72000));
        assertTrue(track.beginCharge("main", "minecraft:trident", 40, null, SHOT));
        assertFalse(track.expired(72039));
        assertFalse(track.abandoned(72040, true));
        assertTrue(track.expired(72040));
        track.stop(false);
        assertFalse(track.expired(72041));
    }

    @Test void eachObserverRejectsDuplicatesAndLateCommandsIndependently() {
        val actor = UUID.randomUUID();
        val projectile = UUID.randomUUID();
        val draw = new WeaponActionCommand(actor, 7, "charge", "off", "minecraft:bow");
        val release = new WeaponActionCommand(actor, 9, "release", "off", "minecraft:bow", projectile);
        for (val track : List.of(new WeaponTrack(), new WeaponTrack())) {
            assertTrue(track.accept(draw, draw.item()));
            track.begin("charge", "off", draw.item(), 25, DRAW, SHOT, null);
            assertFalse(track.accept(draw, draw.item()));
            assertNull(track.cachedRelease(new WeaponActionCommand(actor, 8, "release", "main", draw.item())));
            assertNull(track.cachedRelease(new WeaponActionCommand(actor, 8, "release", "off", "minecraft:trident")));
            assertSame(SHOT, track.cachedRelease(release));
            assertTrue(track.accept(release, ""));
            track.begin("release", "off", release.item(), 29, SHOT, null, projectile);
            assertFalse(track.accept(new WeaponActionCommand(actor, 8, "cancel", "off", draw.item()), ""));
            assertFalse(track.accept(release, ""));
            val cues = new ArrayList<String>();
            track.advance(29, cue -> cues.add(cue.effect()));
            track.advance(39, cue -> cues.add(cue.effect()));
            assertTrue(track.expired(40));
            track.stop(false);
            assertEquals(List.of("spark", "ring", "end"), cues);
            assertFalse(track.accept(release, ""));
            val state = new JsonObject();
            track.describe(state);
            assertEquals(projectile.toString(), state.get("weapon-projectile").getAsString());
            assertEquals(1, state.get("weapon-releases").getAsInt());
            assertEquals(0, state.get("weapon-cancels").getAsInt());
        }
    }

    @Test void oneSwingPerTickIdentityAndCancelCutsOffDelayedCues() {
        val track = new WeaponTrack();
        assertFalse(track.swing(-1));
        val cues = new ArrayList<String>();
        for (int tick : new int[]{15, 15, 15, 22, 22}) {
            if (track.swing(tick)) track.begin("strike", "main", "minecraft:iron_sword", tick, DRAW, null, null);
            track.advance(tick, cue -> cues.add(cue.effect()));
        }
        track.stop(true);
        track.advance(80, cue -> fail());
        assertEquals(List.of("spark", "spark"), cues);
        assertFalse(track.swing(22));
    }

    private static AnimationClip.Track channel(Vector3f point) {
        return new AnimationClip.Track(new float[]{0}, new Vector3f[]{point});
    }

    @Test void weaponOverridesOnlyAuthoredChannelsOnBothVersionsAndPlainModels() {
        val empty = AnimationClip.track(null, 0);
        val unit = AnimationClip.track(null, 1);
        val root = new AnimationClip(1, false, Map.of("arm", new AnimationClip.Channels(
            channel(new Vector3f(0, 0, 45)), channel(new Vector3f(3, 0, 0)), channel(new Vector3f(2)))));
        val turn = new AnimationClip(1, false, Map.of("arm", new AnimationClip.Channels(
            channel(new Vector3f(0, 0, 90)), empty, unit)));
        val track = new WeaponTrack();
        track.begin("strike", "main", "demo:sword", 0, new WeaponActions.Choice("id", "turn", turn, "blade"), null, null);
        val neutral = new AnimationClip(1, false, Map.of());
        for (val mode : List.of(PlayerMotion.Mode.ADD, PlayerMotion.Mode.FALLBACK, PlayerMotion.Mode.OVERRIDE)) {
            List<PlayerMotion.Sample> old = mode == PlayerMotion.Mode.OVERRIDE ? List.of()
                : List.of(new PlayerMotion.Sample("rest", neutral, 0, 1, mode, 0, null, null));
            val pose = new ModelPose(root, 0, null, Set.of(), "walk", Map.of(), 0, 0).withMotion(track.sample(old, 0));
            val joint = new Matrix4f();
            new ModelTransforms().joint(joint, "arm", new Vector3f(), new Vector3f(), pose, null, 0, false);
            val tip = joint.transformPosition(new Vector3f(1, 0, 0));
            assertEquals(3, tip.x, .0001);
            assertEquals(2, tip.y, .0001);
        }
    }
}
