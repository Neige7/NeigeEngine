package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import net.minecraft.util.Mth;

/** Sample the actual arguments passed to vanilla, after passenger, age and walk adjustments. */
class HeldPose {
    int frames;
    float firstAge, displayAge;
    private float body, weight;
    private final float[] values = new float[7];
    private int captured;

    void capture(@NonNull LivingSnapshot state) {
        if (frames++ == 0) {
            firstAge = state.ageInTicks;
            body = state.bodyRot;
        }
        displayAge = firstAge;
        state.bodyRot = body;
        weight = 0;
        state.hold = this;
    }

    void resume(@NonNull LivingSnapshot state, long elapsed) {
        if (frames == 0) return;
        float t = Math.min(1f, elapsed / 250_000_000f);
        weight = t * t * (3 - 2 * t);
        displayAge = Mth.lerp(weight, firstAge, state.ageInTicks);
        if (t < 1) state.hold = this;
    }

    float sample(int field, float live) {
        if ((captured & (1 << field)) == 0) {
            captured |= 1 << field;
            values[field] = live;
        }
        return field < 2 ? Mth.rotLerp(weight, values[field], live) : Mth.lerp(weight, values[field], live);
    }
}
