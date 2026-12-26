package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.world.PlayerSignals.*;

class PlayerControllersTest {
    private static final String FACE = """
        {"version":1,"controllers":[{"name":"face","initial":"open","states":[
          {"name":"open","blend_ticks":2,"transitions":[
            {"to":"aim","when":"aiming"},{"to":"blink","after_ticks":3}]},
          {"name":"blink","clip":"shut","blend_ticks":2,"transitions":[
            {"to":"aim","when":"aiming"},{"to":"open","after_ticks":3}]},
          {"name":"aim","clip":"focus","blend_ticks":2,"transitions":[{"to":"open","when":"!aiming"}]}]}],
         "emotes":[{"clip":"wave","duration_ticks":5,"blend_ticks":2,"cancel_when":"moving || using || hurt"}]}
        """;

    private static AnimationClip.Track track(float x, float y, float z) {
        return new AnimationClip.Track(new float[]{0}, new Vector3f[]{new Vector3f(x, y, z)});
    }

    private static AnimationClip clip(String bone, float x, float turn, float size) {
        return new AnimationClip(1, false, Map.of(bone, new AnimationClip.Channels(
            track(0, 0, turn), track(x, 0, 0), track(size, size, size))));
    }

    private static final Map<String, AnimationClip> CLIPS = Map.of(
        "shut", clip("eye", 8, 60, .2f),
        "focus", clip("eye", 4, 20, .8f),
        "wave", clip("arm", 3, 90, 1),
        "use_mainhand:bow", clip("arm", 0, 45, 1));

    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    private static PlayerMotion actor(String data, Map<String, AnimationClip> clips) {
        var motion = PlayerMotion.read(json("{\"version\":2}"), clips, new HashSet<>());
        return new PlayerMotion(motion, PlayerControllers.read(json(data), clips));
    }

    private static JsonObject describe(PlayerMotion motion) {
        var out = new JsonObject();
        motion.controllers.describe(out);
        return out;
    }

    private static String face(PlayerMotion motion) {
        return describe(motion).getAsJsonObject("player-controllers").get("face").getAsString();
    }

    private static String playing(PlayerMotion motion) {
        return describe(motion).get("player-emote").getAsString();
    }

    private static Matrix4f point(PlayerMotion motion, String bone, float age, AnimationClip base) {
        var pose = new ModelPose(base, 0, null, Set.of(), "base", Map.of(), 0, 0).withMotion(motion.sample(age));
        var matrix = new Matrix4f();
        new ModelTransforms().joint(matrix, bone, new Vector3f(), new Vector3f(), pose, null, 0, false);
        return matrix;
    }

    private static void pose(Matrix4f m, float x, float turn, float size) {
        assertEquals(x, m.m30(), .0001);
        assertEquals(Math.cos(Math.toRadians(turn)) * size, m.m00(), .0001);
        assertEquals(Math.sin(Math.toRadians(turn)) * size, m.m01(), .0001);
    }

    @Test void conditionGrammarIsBoundedAndUsesAndBeforeOr() {
        var c = ControllerParser.condition("helmet && !moving || ride && shield");
        assertTrue(c.matches(HELMET));
        assertTrue(c.matches(HELMET | MOVING | RIDE | SHIELD));
        assertFalse(c.matches(HELMET | MOVING | RIDE));
        assertFalse(c.matches(SHIELD));
        for (String invalid : List.of("", "x", "!", "!!air", "fly &&", "||swim", "turn_right = 1",
                "moving && !moving", "fly | air", "true", "1", "this.a()", "v.a=1;", "loop(3,fly)",
                "moving && ".repeat(8) + "backward", " ".repeat(130) + "moving")) {
            assertThrows(IllegalArgumentException.class, () -> ControllerParser.condition(invalid), invalid);
        }
    }

    @Test void timerAndPriorityArePerActorAndNeverAdvanceDuringSampling() {
        var shared = PlayerControllers.read(json(FACE), CLIPS);
        var base = PlayerMotion.read(json("{\"version\":2}"), CLIPS, new HashSet<>());
        var a = new PlayerMotion(base, shared);
        var b = new PlayerMotion(base, shared);
        for (int i = 20; i < 23; i++) {
            a.controllers.advance(i, 0);
            b.controllers.advance(i, 0);
            assertEquals("open", face(a));
        }
        a.controllers.advance(23, AIMING);
        b.controllers.advance(23, 0);
        for (int i = 0; i < 80; i++) {
            a.controllers.advance(23, 0);
            a.sample(23.8f);
            b.sample(23.4f);
            assertEquals("aim", face(a));
            assertEquals("blink", face(b));
        }
        a.controllers.advance(24, 0);
        assertEquals("open", face(a));
        assertEquals("blink", face(b));
        b.controllers.advance(26, 0);
        assertEquals("open", face(b));
    }

    @Test void blinkToAimInterruptIsContinuousAndFadesToALiveUnderlyingPose() {
        var a = actor(FACE, CLIPS);
        var base = clip("eye", 2, 0, 1);
        a.controllers.advance(0, 0);
        a.controllers.advance(3, 0);
        pose(point(a, "eye", 3, base), 2, 0, 1);
        pose(point(a, "eye", 4, base), 5, 30, .6f);
        a.controllers.advance(4, AIMING);
        pose(point(a, "eye", 4, base), 5, 30, .6f);
        pose(point(a, "eye", 5, base), 4.5f, 25, .7f);
        a.controllers.advance(5, 0);
        pose(point(a, "eye", 5, base), 4.5f, 25, .7f);
        pose(point(a, "eye", 6, base), 3.25f, 12.5f, .85f);
        pose(point(a, "eye", 6, clip("eye", 6, 40, 1)), 5.75f, 37.5f, .85f);
        assertTrue(a.sample(7).isEmpty());
    }

    @Test void oppositeAnglesFollowTheShortArcAndUnwrittenChannelsRemainFree() {
        var clips = new HashMap<>(CLIPS);
        clips.put("focus", AnimationClip.parse(json("""
            {"bones":{"eye":{"rotation":[0,0,-179]}}}
            """)));
        var a = actor(FACE, clips);
        a.controllers.advance(1, AIMING);
        pose(point(a, "eye", 2, clip("eye", 12, 179, 2)), 12, 180, 2);
        pose(point(a, "eye", 3, clip("eye", 10, 170, .8f)), 10, -179, .8f);
    }

    @Test void wheelHasOnePendingRequestAndCancelsAutomaticallyOrExplicitly() {
        var a = actor(FACE, CLIPS);
        var ctl = a.controllers;
        assertFalse(ctl.request("ordinary_manual_clip", false));
        assertTrue(ctl.request("wave", false));
        assertTrue(ctl.request(PlayerControllers.STOP, false));
        ctl.advance(0, 0);
        assertEquals("", playing(a));
        ctl.request("wave", false);
        ctl.advance(1, 0);
        assertEquals("wave", playing(a));
        ctl.advance(3, 0);
        assertEquals("blink", face(a));
        pose(point(a, "arm", 3, null), 3, 90, 1);
        ctl.request(PlayerControllers.STOP, false);
        ctl.advance(4, 0);
        assertEquals("", playing(a));
        pose(point(a, "arm", 5, null), 1.5f, 45, 1);
        ctl.request("wave", false);
        ctl.advance(6, MOVING);
        assertEquals("", playing(a));
        for (long cancel : new long[]{MOVING, HURT, USING}) {
            ctl.reset();
            ctl.request("wave", false);
            ctl.advance(0, 0);
            assertEquals("wave", playing(a));
            ctl.advance(1, cancel);
            assertEquals("", playing(a));
            pose(point(a, "arm", 3, null), 0, 0, 1);
        }
    }

    @Test void manualClipsOwnTheBaseUntilExplicitRelease() {
        var a = actor(FACE, CLIPS);
        assertTrue(a.controllers.request("wave", true));
        assertTrue(a.controllers.request(PlayerControllers.STOP, true));
        assertFalse(a.controllers.request("ordinary_manual_clip", true));
        assertTrue(a.controllers.request("wave", true));
        a.controllers.advance(17, 0);
        assertEquals("", playing(a));
        a.controllers.request("wave", false);
        a.controllers.advance(18, 0);
        assertEquals("wave", playing(a));
    }

    @Test void independentClocksAllowSimultaneousTransitions() {
        var config = json(FACE);
        config.getAsJsonArray("controllers").add(json("""
            {"name":"gear","initial":"free","states":[{"name":"free","transitions":[
            {"to":"hat","when":"helmet","after_ticks":2}]},{"name":"hat","clip":"wave"}]}
            """));
        var a = actor(config.toString(), CLIPS);
        a.controllers.advance(15, 0);
        a.controllers.advance(16, HELMET);
        assertEquals("free", describe(a).getAsJsonObject("player-controllers").get("gear").getAsString());
        a.controllers.advance(18, HELMET);
        assertEquals("blink", face(a));
        assertEquals("hat", describe(a).getAsJsonObject("player-controllers").get("gear").getAsString());
        a.controllers.advance(19, AIMING);
        assertEquals("aim", face(a));
        assertEquals("hat", describe(a).getAsJsonObject("player-controllers").get("gear").getAsString());
    }

    @Test void expirationRetriggerAndRevalidationNeverLeaveStaleWheelOrFaceState() {
        var a = actor(FACE, CLIPS);
        a.controllers.request("wave", false);
        a.controllers.advance(0, 0);
        a.controllers.request("wave", false);
        a.controllers.advance(4, 0);
        a.controllers.advance(8, 0);
        assertEquals("wave", playing(a));
        a.controllers.advance(9, AIMING);
        assertEquals("", playing(a));
        a.controllers.request("wave", false);
        a.controllers.reset();
        assertTrue(a.sample(10).isEmpty());
        a.controllers.advance(350, 0);
        assertEquals("open", face(a));
        assertEquals("", playing(a));
        assertTrue(a.sample(350).isEmpty());
    }

    @Test void faceOverlayKeepsTheActualWeaponAndLowerLayers() {
        var a = actor(FACE, CLIPS);
        a.update(0, true, "use_mainhand:bow", "", -1, null, null);
        a.controllers.advance(0, USING | AIMING);
        a.controllers.advance(2, USING | AIMING);
        pose(point(a, "arm", 2, null), 0, 45, 1);
        pose(point(a, "eye", 2, null), 4, 20, .8f);
        assertEquals(List.of("use_mainhand:bow", "focus"), a.sample(2).stream().map(PlayerMotion.Sample::name).toList());
        var legacy = PlayerMotion.read(json("{\"version\":1}"), CLIPS, new HashSet<>());
        assertThrows(IllegalArgumentException.class, () -> new PlayerMotion(legacy, PlayerControllers.read(json(FACE), CLIPS)));
        assertNull(new PlayerMotion(legacy).controllers);
    }

    @Test void cyclingControllersChangeOnlyOncePerTickAndNeverGrowAStackOfOldPoses() {
        var a = actor("""
            {"version":1,"controllers":[{"name":"face","initial":"a","states":[
              {"name":"a","clip":"shut","blend_ticks":20,"transitions":[{"to":"b","when":"moving"}]},
              {"name":"b","clip":"focus","blend_ticks":20,"transitions":[{"to":"a","when":"moving"}]}]}]}
            """, CLIPS);
        for (int tick = 0; tick < 2000; tick++) {
            var before = tick == 0 ? null : point(a, "eye", tick, null);
            a.controllers.advance(tick, MOVING);
            assertEquals(tick % 2 == 0 ? "b" : "a", face(a));
            var samples = a.sample(tick);
            assertEquals(1, samples.size());
            assertEquals(1, samples.get(0).transition().from().size());
            assertTrue(before == null || before.equals(point(a, "eye", tick, null), .0001f));
        }
    }

    private static void reject(JsonObject cfg) {
        assertThrows(IllegalArgumentException.class, () -> PlayerControllers.read(cfg, CLIPS), cfg::toString);
    }

    @Test void invalidControllerNeverPartiallyInstallsValidSiblings() {
        for (String invalid : List.of("{}", "{\"version\":1}", "{\"version\":2}", FACE.replace("aiming", "typo"),
                FACE.replace("\"to\":\"aim\"", "\"to\":\"ghost\""), FACE.replace("\"shut\"", "\"missing\""),
                FACE.replace("\"name\":\"blink\"", "\"name\":\"open\""), FACE.replace("initial", "start"),
                FACE.replace("\"initial\":\"open\"", "\"initial\":\"unknown\""),
                FACE.replace("\"after_ticks\":3", "\"after_ticks\":0"),
                FACE.replace("\"after_ticks\":3", "\"after_ticks\":3.00000000001"),
                FACE.replace("\"after_ticks\":3", "\"after_ticks\":\"2\""),
                FACE.replace("\"after_ticks\":3", "\"after_ticks\":99999"),
                FACE.replace("\"duration_ticks\":5,", ""), FACE.replace("blend_ticks\":2", "blend_ticks\":21"),
                FACE.replace("blend_ticks\":2", "blend_ticks\":-1"), FACE.replace("\"when\":\"aiming\"", "\"when\":\"\""),
                FACE.replace(",\"when\":\"aiming\"", ""), FACE.replace("\"version\":1", "\"version\":true"),
                FACE.replace("\"controllers\":[", "\"controllers\":[false,"),
                FACE.replace("\"wave\"", "\"two words\""))) reject(json(invalid));
        assertThrows(IllegalArgumentException.class,
            () -> ControllerParser.read(json(FACE), CLIPS, name -> !name.equals("eye")));
        var valid = json(FACE);
        var graphs = valid.getAsJsonArray("controllers");
        graphs.add(graphs.get(0));
        reject(valid);
        var invalid = json(FACE);
        var emotes = invalid.getAsJsonArray("emotes");
        emotes.add(emotes.get(0));
        reject(invalid);
    }

    @Test void enforcesCapacityBeforeTheFirstTick() {
        var cfg = json(FACE);
        var controllers = cfg.getAsJsonArray("controllers");
        var graph = controllers.get(0).getAsJsonObject();
        var states = graph.getAsJsonArray("states");
        var open = states.get(0).getAsJsonObject();
        JsonArray transitions = open.getAsJsonArray("transitions");
        while (transitions.size() < 8) transitions.add(transitions.get(0));
        while (states.size() < 16) {
            var next = open.deepCopy();
            next.addProperty("name", "state" + states.size());
            states.add(next);
        }
        assertDoesNotThrow(() -> PlayerControllers.read(cfg, CLIPS));
        transitions.add(transitions.get(0));
        reject(cfg);
        transitions.remove(8);
        var extra = open.deepCopy();
        extra.addProperty("name", "overflow");
        states.add(extra);
        reject(cfg);
        states.remove(16);
        var second = graph.deepCopy();
        second.addProperty("name", "more");
        controllers.add(second);
        reject(cfg); // total edge budget
        controllers.remove(1);
        while (controllers.size() < 5) controllers.add(json("{\"name\":\"g" + controllers.size()
            + "\",\"initial\":\"rest\",\"states\":[{\"name\":\"rest\"}]}"));
        reject(cfg);
        var clips = new HashMap<>(CLIPS);
        var bones = new HashMap<String, AnimationClip.Channels>();
        for (int i = 0; i < 65; i++) bones.put("bone" + i, clips.get("shut").bones().get("eye"));
        clips.put("shut", new AnimationClip(1, false, bones));
        assertThrows(IllegalArgumentException.class, () -> PlayerControllers.read(json(FACE), clips));
    }

    @Test void controllerClipsMustBeLocalPoseTracksWithoutEffects() {
        var clips = new HashMap<>(CLIPS);
        clips.put("wave", new AnimationClip(1, false, CLIPS.get("wave").bones(),
            List.of(new AnimationClip.Cue(0, "sound", "bell", ""))));
        assertThrows(IllegalArgumentException.class, () -> PlayerControllers.read(json(FACE), clips));
        clips.put("wave", new AnimationClip(.05f, false, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> PlayerControllers.read(json(FACE), clips));
    }
}
