package pers.neige.engine.client.effect.world;

import lombok.NonNull;

/** Forge exposes a snapshot only to the replacement model, never mutate the live entity. */
class HeldPose {
    int frames;
    float firstAge, displayAge;
    private float body;

    void capture(@NonNull LivingSnapshot state) {
        if (frames++ == 0) {
            firstAge = state.ageInTicks;
            body = state.bodyRot;
        }
        displayAge = firstAge;
        state.bodyRot = body;
    }

    void resume(@NonNull LivingSnapshot state, long elapsed) {
        displayAge = state.ageInTicks;
    }
}
