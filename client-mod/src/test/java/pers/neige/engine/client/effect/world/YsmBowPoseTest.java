package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import static org.junit.jupiter.api.Assertions.*;

class YsmBowPoseTest {
    private static final float RAD = (float) (Math.PI / 180);

    @Test void reachesTheStringOnBothSidesWithoutChangingBoneLengths() {
        for (int s : new int[]{-1, 1}) {
            var a = new Vector3f(s * .725f, -5.95f, .025f);
            var b = new Vector3f(0, -5.5f, 0);
            var target = new Vector3f(s * 1.25f, .3f, -7);
            var fit = YsmBowPose.solve(a, b, target, new Vector3f(s, .15f, 0));
            assertNotNull(fit);
            var r = new Vector3f(fit.shoulder()).mul(RAD);
            var q = new Quaternionf().rotationZYX(r.z, r.y, r.x);
            var elbow = q.transform(new Vector3f(a));
            var hand = q.transform(new Vector3f(b).rotateX(fit.elbow() * RAD)).add(elbow);
            assertTrue(s * elbow.x > 3);
            assertEquals(0, hand.distance(target), .0001);
            assertEquals(a.length(), elbow.length(), .0001);
            assertEquals(b.length(), hand.distance(elbow), .0001);
        }
    }

    @Test void invalidTargetsDoNotForceABrokenPose() {
        var a = new Vector3f(0, -5, 0);
        var pole = new Vector3f(1, 0, 0);
        for (var target : new Vector3f[]{new Vector3f(), new Vector3f(0,0,-20), new Vector3f(4,0,0)}) {
            assertNull(YsmBowPose.solve(a, a, target, pole));
        }
        assertNull(YsmBowPose.solve(new Vector3f(), a, new Vector3f(0, 0, -3), pole));
    }

    // The slack string occupies ten solid texels. Project all eight corners
    // of each through the wrist, including the sprite's one-texel thickness.
    private static float insideGap(Vector3f angle, int outward, float scale) {
        var q = new Quaternionf().rotationZYX(angle.z * RAD, angle.y * RAD, angle.x * RAD);
        float gap = Float.MAX_VALUE;
        for (int i = 0; i < 10; ++i) for (int corner = 0; corner < 8; ++corner) {
            float x = 4 + i + (corner & 1) - 5.5f;
            float y = 2 + i + ((corner >> 1) & 1) - 9.5f;
            float z = ((corner >> 2) & 1) - .5f;
            float diagonal = (float) Math.sqrt(.5);
            var point = new Vector3f(z, (x - y) * diagonal, -(x + y) * diagonal).mul(.9f * scale);
            gap = Math.min(gap, -outward * q.transform(point).x - 1.6f);
        }
        return gap;
    }

    @Test void slackStringClearsBothCuffsThroughoutRelease() {
        for (int sign : new int[]{1, -1}) {
            String side = sign > 0 ? "Right" : "Left";
            var carry = YsmBowPose.carryAngles(side);
            var marker = drawMarker(sign, 15);
            YsmBowPose.fitRelease(marker, side);
            var start = new Vector3f();
            marker.rotation().sample(1, start);
            assertTrue(sign * start.z > 15);
            var scale = new Vector3f();
            marker.scale().sample(1, scale);
            assertEquals(new Vector3f(1.5f), scale);
            for (int tick = 0; tick <= 100; ++tick) {
                float t = tick / 100f;
                var wrist = new Vector3f(start).lerp(carry, t);
                assertTrue(insideGap(wrist, sign, scale.x * (1 - t) + t) > .1f);
            }
        }
        assertTrue(insideGap(new Vector3f(15, -27, 27), 1, 1) < 0);
    }

    private static AnimationClip.Channels drawMarker(int sign, int end) {
        var json = """
            {"animation_length":1,"bones":{"marker":{
              "rotation":{"0":[-0.0,-0.0,%s],"0.5":[-0.0,-0.0,%s],"1":[-0.0,-0.0,%s]},
              "scale":{"0":1,"0.5":1,"1":2}}}}
            """.formatted(47.5 * sign, 47.5 * sign, end * sign);
        return AnimationClip.parse(JsonParser.parseString(json).getAsJsonObject()).bones().get("marker");
    }

    @Test void leavesCustomFullDrawMarkerAlone() {
        var custom = drawMarker(1, 16);
        YsmBowPose.fitRelease(custom, "Right");
        var end = new Vector3f();
        custom.rotation().sample(1, end);
        assertEquals(16, end.z);
        custom.scale().sample(1, end);
        assertEquals(new Vector3f(2), end);
    }

    @Test void onlyTheDefaultRaiseGetsTheHeadAndCollarCorrection() {
        var joints = new HashMap<String, YsmBowPose.Joint>();
        joints.put("UpperBody", new YsmBowPose.Joint("UpBody", new Vector3f(), new Vector3f()));
        joints.put("Arm", new YsmBowPose.Joint("UpperBody", new Vector3f(), new Vector3f()));
        for (String side : new String[]{"Right", "Left"}) {
            int s = side.equals("Right") ? 1 : -1;
            joints.put(side + "Arm", new YsmBowPose.Joint("Arm",
                new Vector3f(s * 3.4f, 31.025f, 0), new Vector3f(0, 0, s * 18)));
            joints.put(side + "ForeArm", new YsmBowPose.Joint(side + "Arm",
                new Vector3f(s * 4.125f, 25.075f, .025f), new Vector3f()));
            var palm = new Vector3f(s * 4.125f, 19.575f, .025f);
            joints.put(side + "Hand", new YsmBowPose.Joint(side + "ForeArm", palm, new Vector3f()));
            joints.put(side + "HandLocator", new YsmBowPose.Joint(side + "Hand", palm, new Vector3f()));
        }
        for (boolean custom : new boolean[]{false, true}) {
            var draw = AnimationClip.parse(JsonParser.parseString("""
                {"animation_length":1,"loop":"hold_on_last_frame","bones":{
                  "UpBody":{"rotation":[3.3031,75,0.8413]},
                  "RightArm":{"rotation":{"0":[51.4704,-7.4448,-28.9102],
                    "0.5":[112.6097,-29.4633,-11.3843],"1":[77.0228,-61.5595,-5.0828]}},
                  "RightForeArm":{"rotation":[0,0,0]},
                  "LeftArm":{"rotation":{"0":[51,-33,-57],"1":[-20.9526,-11.0157,-62.6916]}},
                  "LeftForeArm":{"rotation":{"0":[72.5,0,0],"1":[155,0,0]}},
                  "RightHandLocator":{"rotation":{"0":[0,0,47.5],"0.5":[0,0,47.5],"1":[0,0,15]},
                    "scale":{"0":1,"0.5":1,"1":2}}}}
                """).getAsJsonObject());
            var lift = draw.bones().get("RightArm").rotation().values();
            if (custom) lift[0].x = 52;
            YsmBowPose.prepare(joints, new HashMap<>(Map.of("use_mainhand:bow", draw)));
            var marker = draw.bones().get("RightHandLocator");
            assertEquals(custom ? 52 : 60, lift[0].x);
            assertEquals(custom ? 112.6097f : 82, lift[1].x);
            assertEquals(custom ? 15 : 36, marker.rotation().values()[2].z);
            assertEquals(custom ? 2 : 1.5f, marker.scale().values()[2].x);
        }
    }

    @Test void tucksElbowBeforeRevealAndPreservesTheHiddenReachAndMarkerChannels() {
        var joints = Map.of(
            "RightArm", new YsmBowPose.Joint("Arm", new Vector3f(3, 31, 0), new Vector3f(0, 0, 18)),
            "RightForeArm", new YsmBowPose.Joint("RightArm", new Vector3f(4, 25, 0), new Vector3f()),
            "RightHand", new YsmBowPose.Joint("RightForeArm", new Vector3f(4, 19, 0), new Vector3f()),
            "RightHandLocator", new YsmBowPose.Joint("RightHand", new Vector3f(4, 19, 0), new Vector3f()));
        var carry = AnimationClip.parse(JsonParser.parseString("""
            {"animation_length":2,"loop":"hold_on_last_frame","bones":{
              "RightArm":{"rotation":{"0":[0,0,0],"1":[0,0,70],"2":[-21,0,1]}},
              "RightForeArm":{"rotation":[35,0,0]},
              "RightHandLocator":{"scale":{"1":0,"1.25":1},"position":{"1":[0,-6,0],"1.7":[0,0,0]}}}}
            """).getAsJsonObject());
        var clips = new HashMap<>(Map.of("hold_mainhand:bow", carry));
        YsmBowPose.prepare(joints, clips);
        var bones = clips.get("hold_mainhand:bow").bones();
        var arm = bones.get("RightArm").rotation();
        var r = new Vector3f();
        arm.sample(0, r);
        assertEquals(new Vector3f(), r);
        arm.sample(1, r);
        assertTrue(r.x > 0);
        assertTrue(0 < r.z + 18 && r.z + 18 < 30);
        arm.sample(2, r);
        var wrist = new Vector3f(0, -6, 0).rotateX(35 * RAD).add(1, -6, 0).rotateX(r.x * RAD);
        assertTrue(wrist.z < -5 && wrist.y < -7);
        var marker = bones.get("RightHandLocator");
        marker.rotation().sample(1, r);
        assertTrue(insideGap(r, 1, 1) > .1f);
        marker.scale().sample(.5f, r);
        assertEquals(new Vector3f(), r);
        marker.position().sample(2, r);
        assertEquals(new Vector3f(), r);
    }

    @Test void authoredLocatorRotationTakesPriority() {
        var joints = Map.of(
            "RightArm", new YsmBowPose.Joint("Arm", new Vector3f(3, 31, 0), new Vector3f(0, 0, 18)),
            "RightForeArm", new YsmBowPose.Joint("RightArm", new Vector3f(4, 25, 0), new Vector3f()),
            "RightHand", new YsmBowPose.Joint("RightForeArm", new Vector3f(4, 19, 0), new Vector3f()),
            "RightHandLocator", new YsmBowPose.Joint("RightHand", new Vector3f(4, 19, 0), new Vector3f()));
        var custom = AnimationClip.parse(JsonParser.parseString("""
            {"animation_length":2,"loop":"hold_on_last_frame","bones":{
              "RightArm":{"rotation":{"0":[0,0,0],"1":[0,0,70],"2":[-21,0,1]}},
              "RightForeArm":{"rotation":[35,0,0]},
              "RightHandLocator":{"rotation":[5,6,7],"scale":{"1":0,"1.25":1}}}}
            """).getAsJsonObject());
        var clips = new HashMap<>(Map.of("hold_mainhand:bow", custom));
        YsmBowPose.prepare(joints, clips);
        assertSame(custom, clips.get("hold_mainhand:bow"));
        var r = new Vector3f();
        custom.bones().get("RightArm").rotation().sample(2, r);
        assertEquals(new Vector3f(-21, 0, 1), r);
    }
}
