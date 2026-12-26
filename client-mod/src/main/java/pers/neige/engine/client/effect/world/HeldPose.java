package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

class HeldPose {
    int frames;
    float firstAge, displayAge;
    private float body, yaw, pitch, walk, speed, head, golem;

    void capture(@NonNull LivingEntityRenderState state) {
        if (frames++==0) {
            firstAge=state.ageInTicks;
            body=state.bodyRot; yaw=state.yRot; pitch=state.xRot;
            walk=state.walkAnimationPos; speed=state.walkAnimationSpeed; head=state.wornHeadAnimationPos;
            if (state instanceof IronGolemRenderState iron) golem=iron.attackTicksRemaining;
        }
        displayAge=state.ageInTicks=firstAge;
        state.bodyRot=body; state.yRot=yaw; state.xRot=pitch;
        state.walkAnimationPos=walk;state.walkAnimationSpeed=speed;state.wornHeadAnimationPos=head;
        if (state instanceof IronGolemRenderState iron) iron.attackTicksRemaining=golem;
    }
    void resume(@NonNull LivingEntityRenderState state, long elapsed) {
        if(frames==0)return;
        // Vanilla animation inputs come from the still-running game. Rejoin them
        // from the held frame without copying stored transforms into the world.
        float t=Math.clamp(elapsed/250_000_000f,0,1);
        float k=t*t*(3-2*t);
        displayAge=state.ageInTicks=firstAge+k*(state.ageInTicks-firstAge);
        state.bodyRot=net.minecraft.util.Mth.rotLerp(k,body,state.bodyRot);
        state.yRot=net.minecraft.util.Mth.rotLerp(k,yaw,state.yRot);
        state.xRot=pitch+k*(state.xRot-pitch);
        state.walkAnimationPos=walk+k*(state.walkAnimationPos-walk);
        state.walkAnimationSpeed=speed+k*(state.walkAnimationSpeed-speed);
        state.wornHeadAnimationPos=head+k*(state.wornHeadAnimationPos-head);
        if(state instanceof IronGolemRenderState iron)iron.attackTicksRemaining=golem+k*(iron.attackTicksRemaining-golem);
    }
}
