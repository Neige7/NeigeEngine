package pers.neige.engine.client.effect.world;

import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;

/** Local transforms for motion version 2. Scratch vectors belong to the caller, never to the shared clip. */
final class MotionMixer {
    private MotionMixer() {}

    static void apply(String name, ModelPose pose, AnimationClip.@Nullable Channels base,
                      BoneBlend.@Nullable Pose source, Molang.@Nullable Context context, Vector3f rest,
                      Vector3f position, Vector3f rotation, Vector3f scale, Vector3f scratch) {
        val layers = pose.motion();
        val blend = pose.blend();
        float p = base != null && base.position().defined() ? 0 : 1;
        boolean authored = base != null && base.rotation().defined();
        float r = authored ? 0 : 1;
        float s = base != null && base.scale().defined() ? 0 : 1;
        if (source != null) {
            p = blend.free(source.freePosition(), p);
            r = blend.free(source.freeRotation(), r);
            s = blend.free(source.freeScale(), s);
        }
        int first = 0;
        while (first < layers.size() && layers.get(first).mode() == PlayerMotion.Mode.FALLBACK) first++;
        // Scan high to low. Each component consumes at most one fallback, including an explicit zero.
        boolean resolved = false;
        for (int i = first - 1; i >= 0 && (p > 0 || r > 0 || s > 0); i--) {
            val layer = layers.get(i);
            val part = layer.clip().bones().get(name);
            if (part == null) continue;
            if (p > 0 && part.position().defined()) {
                part.position().sample(layer.time(), scratch, context, null);
                position.fma(p, scratch);
                p = 0;
            }
            if (r > 0 && part.rotation().defined()) {
                part.rotation().sample(layer.time(), scratch, context, rest);
                if (r == 1) rotation.set(scratch);
                else {
                    blend.authored(source, rotation, authored, r);
                    BoneBlend.rotate(scratch, rotation, 1 - r);
                }
                resolved = true;
                r = 0;
            }
            if (s > 0 && part.scale().defined()) {
                part.scale().sample(layer.time(), scratch, context, null);
                scale.fma(s, scratch.sub(1, 1, 1));
                s = 0;
            }
        }
        if (!resolved && source != null) blend.rotate(source.rotation(), rotation);
        for (int i = first; i < layers.size(); i++) {
            val layer = layers.get(i);
            val part = layer.clip().bones().get(name);
            if (layer.transition() != null) {
                transition(name, layer, part, context, rest, position, rotation, scale, scratch);
                continue;
            }
            if (part == null) continue;
            // The incoming fade already attenuates overlapping channels of the outgoing clip.
            val next = layer.incoming() == null ? null : layer.incoming().bones().get(name);
            if (part.position().defined()) {
                part.position().sample(layer.time(), scratch, context, null);
                position.lerp(scratch, next != null && next.position().defined() ? layer.previousWeight() : layer.weight());
            }
            if (part.rotation().defined()) {
                part.rotation().sample(layer.time(), scratch, context, rest);
                if (layer.mode() == PlayerMotion.Mode.PARALLEL) rotation.add(scratch);
                else {
                    float weight = next != null && next.rotation().defined() ? layer.previousWeight() : layer.weight();
                    BoneBlend.rotate(rotation, scratch, weight);
                    rotation.set(scratch);
                }
            }
            if (part.scale().defined()) {
                part.scale().sample(layer.time(), scratch, context, null);
                scale.lerp(scratch, next != null && next.scale().defined() ? layer.previousWeight() : layer.weight());
            }
        }
    }

    /** The snapshot contains weighted deltas from rest, plus how much of the live layer remains free. */
    private static void transition(String name, PlayerMotion.Sample layer, AnimationClip.@Nullable Channels part,
                                   Molang.@Nullable Context context, Vector3f rest, Vector3f position,
                                   Vector3f rotation, Vector3f scale, Vector3f scratch) {
        var blend = layer.transition();
        if (part == null && !blend.from().containsKey(name)) return;
        var old = blend.source(name);
        float w = blend.weight();
        boolean p = part != null && part.position().defined();
        boolean r = part != null && part.rotation().defined();
        boolean s = part != null && part.scale().defined();
        if (p || old.freePosition() < 1) {
            position.mul(blend.free(old.freePosition(), p ? 0 : 1)).fma(1 - w, old.position());
            if (p && w > 0) {
                part.position().sample(layer.time(), scratch, context, null);
                position.fma(w, scratch);
            }
        }
        float free = blend.free(old.freeRotation(), r ? 0 : 1);
        if (free < 1) {
            if (r) part.rotation().sample(layer.time(), scratch, context, rest);
            blend.authored(old, scratch, r, free);
            BoneBlend.rotate(rotation, scratch, 1 - free);
            rotation.set(scratch);
        }
        if (s || old.freeScale() < 1) {
            float live = blend.free(old.freeScale(), s ? 0 : 1);
            scale.mul(live).fma(1 - w, old.scale()).sub(live, live, live);
            if (s) part.scale().sample(layer.time(), scratch, context, null);
            else scratch.set(1);
            scale.fma(w, scratch);
        }
    }
}
