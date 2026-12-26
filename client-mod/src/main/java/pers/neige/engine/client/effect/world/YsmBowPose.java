package pers.neige.engine.client.effect.world;

import java.util.HashMap;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.AnimationClip.Channels;
import pers.neige.engine.client.effect.AnimationClip.Track;

/** Load-time fit for the standard YSM two-link arms and the vanilla bow sprite. */
final class YsmBowPose {
    private static final float RAD = (float) (Math.PI / 180);
    record Joint(String parent, Vector3f pivot, Vector3f rest) {}
    record Angles(Vector3f shoulder, float elbow) {}

    private YsmBowPose() {}

    static void prepare(Map<String, Joint> joints, Map<String, AnimationClip> clips) {
        for (String side : new String[]{"Right", "Left"}) {
            String hand = side.equals("Right") ? "mainhand" : "offhand";
            String key = "hold_" + hand + ":bow";
            var hold = clips.get(key);
            var draw = clips.get("use_" + hand + ":bow");
            if (hold != null && !hold.loop()) clips.put(key, carry(joints, hold, side));
            if (draw != null && !draw.loop()) aim(joints, draw, side);
        }
    }

    private static boolean chain(Map<String, Joint> joints, String side) {
        var shoulder = joints.get(side + "Arm");
        var elbow = joints.get(side + "ForeArm");
        var palm = joints.get(side + "Hand");
        var marker = joints.get(side + "HandLocator");
        return shoulder != null && elbow != null && palm != null && marker != null
            && "Arm".equals(shoulder.parent) && (side + "Arm").equals(elbow.parent)
            && (side + "ForeArm").equals(palm.parent) && (side + "Hand").equals(marker.parent)
            && elbow.rest.lengthSquared() == 0 && palm.rest.lengthSquared() == 0 && marker.rest.lengthSquared() == 0
            && marker.pivot.distance(palm.pivot) < .01f;
    }

    private static Vector3f last(Track t) { return t.values()[t.values().length - 1]; }

    private static boolean simple(Channels c) {
        if (c == null || c.position().defined() || c.scale().defined()) return false;
        var r = c.rotation();
        return r.defined() && r.expressions() == null && r.incoming() == null && !r.global();
    }

    private static Quaternionf turn(Vector3f degrees) {
        return new Quaternionf().rotationZYX(degrees.z * RAD, degrees.y * RAD, degrees.x * RAD);
    }

    // Locator angles in forearm space. The string remains on the medial side
    // of the cuff even when the arm swings out or the body turns.
    static Vector3f carryAngles(String side) {
        int sign = side.equals("Right") ? 1 : -1;
        return new Vector3f(14.5f, -sign * 21, sign * 50.25f);
    }

    private static Vector3f reach(Map<String, Joint> joints, String side, Vector3f shoulder, Vector3f elbow) {
        var upper = joints.get(side + "Arm");
        var fore = joints.get(side + "ForeArm");
        var wrist = new Vector3f(joints.get(side + "Hand").pivot).sub(fore.pivot);
        turn(elbow).transform(wrist);
        return turn(new Vector3f(upper.rest).add(shoulder)).transform(wrist.add(fore.pivot).sub(upper.pivot));
    }

    private static AnimationClip carry(Map<String, Joint> joints, AnimationClip clip, String side) {
        var upper = clip.bones().get(side + "Arm");
        var fore = clip.bones().get(side + "ForeArm");
        var key = side + "HandLocator";
        var marker = clip.bones().get(key);
        if (!chain(joints, side) || !simple(upper) || !simple(fore) || marker == null
            || marker.rotation().defined() || !marker.scale().defined()) return clip;
        var shoulder = upper.rotation();
        var elbow = last(fore.rotation());
        if (shoulder.times().length < 2 || shoulder.times()[shoulder.times().length - 1] > clip.duration()) return clip;
        var rest = last(shoulder);
        var offset = reach(joints, side, rest, elbow);
        // Only lift a hanging, rearward carry. Preserve the reach behind the back
        // while the marker is hidden and ease the correction in as the arm lowers.
        if (offset.z < 0 || offset.y >= 0 || rest.x >= 0 || elbow.x <= 0) return clip;
        float lift = (float) Math.toDegrees(Math.atan2(offset.z, -offset.y)) + 49.5f;
        if (!(lift > 0 && lift < 75)) return clip;
        var scale = marker.scale();
        float reveal = scale.times()[0];
        float start = clip.duration() - .48f;
        if (scale.expressions() != null || scale.incoming() != null || scale.values()[0].lengthSquared() != 0
            || reveal < .2f || reveal >= start || !last(scale).equals(1, 1, 1)
            || clip.bones().containsKey(side + "Hand")) return clip;
        int sign = side.equals("Right") ? 1 : -1;
        float ready = rest.x + lift;
        float shoulderRoll = joints.get(side + "Arm").rest.z;
        var bend = new Vector3f();
        for (int i = 0; i < shoulder.times().length; ++i) {
            float time = shoulder.times()[i];
            // Tuck the elbow in before the first visible frame. Then lower
            // the shoulder as the forearm bends to meet the handle.
            float t = Math.clamp(1 + (time - reveal) / .18f, 0, 1);
            float blend = t * t * (3 - 2 * t);
            if (blend == 0) continue;
            fore.rotation().sample(time, bend);
            float extension = 1 - Math.clamp(bend.x / elbow.x, 0, 1);
            var arm = shoulder.values()[i];
            // Reach past the front hem before curling the forearm inward.
            arm.x += (ready + 19 * extension - arm.x) * blend;
            arm.z += (sign * (11.5f + 13.5f * extension) - shoulderRoll - arm.z) * blend;
        }
        var wrist = new Track(new float[]{0}, new Vector3f[]{carryAngles(side)});
        var bones = new HashMap<>(clip.bones());
        bones.put(key, new Channels(wrist, marker.position(), marker.scale(), marker.visible()));
        return new AnimationClip(clip.duration(), false, Map.copyOf(bones), clip.cues());
    }

    private static void aim(Map<String, Joint> joints, AnimationClip clip, String side) {
        String pull = side.equals("Right") ? "Left" : "Right";
        var body = clip.bones().get("UpBody");
        var bow = clip.bones().get(side + "Arm");
        var grip = clip.bones().get(side + "ForeArm");
        var upper = clip.bones().get(pull + "Arm");
        var fore = clip.bones().get(pull + "ForeArm");
        if (body == null || !chain(joints, side) || !chain(joints, pull)
            || !joints.containsKey("Arm") || !"UpperBody".equals(joints.get("Arm").parent)
            || !joints.containsKey("UpperBody") || !"UpBody".equals(joints.get("UpperBody").parent)
            || !simple(bow) || !simple(grip) || !simple(upper) || !simple(fore)) return;
        var shoulder = joints.get(pull + "Arm");
        var elbow = joints.get(pull + "ForeArm");
        var a = new Vector3f(elbow.pivot).sub(shoulder.pivot);
        var b = new Vector3f(joints.get(pull + "Hand").pivot).sub(elbow.pivot);
        var angles = new Vector3f();
        body.rotation().sample(clip.duration(), angles);
        var torso = turn(angles);
        var front = torso.transform(reach(joints, side, last(bow.rotation()), last(grip.rotation()))
            .add(joints.get(side + "Arm").pivot));
        var rear = torso.transform(reach(joints, pull, last(upper.rotation()), last(fore.rotation()))
            .add(shoulder.pivot));
        float length = a.length() + b.length();
        if (front.z > -.8f * length || rear.z <= 0 || last(fore.rotation()).x < 120
            || upper.rotation().times().length < 2 || fore.rotation().times().length < 2) return;
        // For a level shot, anchor the string just in front of the chin. Solve
        // in the shoulder parent frame so the authored look rotation still applies.
        var marker = clip.bones().get(side + "HandLocator");
        int sign = side.equals("Right") ? 1 : -1;
        boolean standard = defaultMarker(marker, sign) && defaultRaise(bow.rotation(), sign);
        // The standard head and collar extend ahead of the chin. Leave room
        // for the thick sprite and front hair when bringing the nock to aim.
        front.z = -(standard ? .60f : .34f) * length;
        var inverse = torso.invert();
        var target = inverse.transform(front).sub(shoulder.pivot);
        var pole = inverse.transform(new Vector3f(side.equals("Right") ? -1 : 1, .15f, 0));
        var fit = solve(a, b, target, pole);
        if (fit == null) return;
        last(upper.rotation()).set(fit.shoulder).sub(shoulder.rest);
        last(fore.rotation()).set(fit.elbow, 0, 0);
        // Full draw is aligned by the two hand positions. On release the
        // physical string is slack immediately, while the pose blends back
        // over several ticks. Give the Default locator enough roll for both.
        if (standard) {
            fitRelease(marker, side);
            // Reach forward as the torso turns. A high, sideways sweep runs
            // the top of a drawn bow through the actor's head on the way up.
            var r = bow.rotation().values();
            r[0].set(60, -36 * sign, -10 * sign);
            r[1].set(82, -56 * sign, -8 * sign);
        }
    }

    static void fitRelease(Channels marker, String side) {
        int sign = side.equals("Right") ? 1 : -1;
        if (!defaultMarker(marker, sign)) return;
        last(marker.rotation()).z = sign * 36;
        last(marker.scale()).set(1.5f);
    }

    private static boolean defaultMarker(Channels marker, int sign) {
        return marker != null && !marker.position().defined()
            && defaultDraw(marker.rotation(), new Vector3f(0, 0, 47.5f * sign), new Vector3f(0, 0, 15 * sign))
            && defaultDraw(marker.scale(), new Vector3f(1), new Vector3f(2));
    }

    private static boolean defaultRaise(Track track, int sign) {
        var times = track.times();
        var keys = track.values();
        return times.length == 3 && times[0] == 0 && times[1] == .5f && times[2] == 1
            && keys[0].distanceSquared(51.4704f, -7.4448f * sign, -28.9102f * sign) < 1e-6f
            && keys[1].distanceSquared(112.6097f, -29.4633f * sign, -11.3843f * sign) < 1e-6f
            && keys[2].distanceSquared(77.0228f, -61.5595f * sign, -5.0828f * sign) < 1e-6f;
    }

    private static boolean defaultDraw(Track track, Vector3f start, Vector3f end) {
        var times = track.times();
        var keys = track.values();
        // X/Y are negated on import. Compare geometrically so -0.0 matches 0.
        return track.defined() && !track.global() && track.expressions() == null && track.incoming() == null
            && times.length == 3 && times[0] == 0 && times[1] == .5f && times[2] == 1
            && keys[0].distanceSquared(start) == 0 && keys[1].distanceSquared(start) == 0
            && keys[2].distanceSquared(end) == 0;
    }

    // X-hinge arm. Bend to the target distance, then place the elbow on the
    // side indicated by the pole without changing either bone's length.
    static Angles solve(Vector3f a, Vector3f b, Vector3f target, Vector3f pole) {
        float radius = (float) (Math.hypot(a.y, a.z) * Math.hypot(b.y, b.z));
        if (radius < 1e-5f || target.lengthSquared() < 1e-5f) return null;
        float cosine = ((target.lengthSquared() - a.lengthSquared() - b.lengthSquared()) * .5f - a.x * b.x) / radius;
        if (!(Math.abs(cosine) < 1)) return null;
        float flex = (float) (Math.acos(cosine) + Math.atan2(a.z, a.y) - Math.atan2(b.z, b.y));
        flex = (float) Math.IEEEremainder(flex, Math.PI * 2);
        var wrist = new Vector3f(b).rotateX(flex).add(a);
        var face = new Quaternionf().rotationTo(wrist, target);
        var axis = new Vector3f(target).normalize();
        var from = face.transform(new Vector3f(a)).cross(axis);
        var to = new Vector3f(pole).cross(axis);
        if (from.lengthSquared() < 1e-6f || to.lengthSquared() < 1e-6f) return null;
        float roll = (float) Math.atan2(axis.dot(new Vector3f(from).cross(to)), from.dot(to));
        var r = new Quaternionf().rotationAxis(roll, axis.x, axis.y, axis.z).mul(face)
            .getEulerAnglesZYX(new Vector3f()).div(RAD);
        return r.isFinite() && flex > 0 ? new Angles(r, flex / RAD) : null;
    }
}
