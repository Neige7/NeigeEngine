package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import pers.neige.engine.client.platform.ClientAccess;

/** Pauses the victim's presentation. Never changes an entity, its AI, or client tick speed. */
final class PoseHold {
    private static final int LIMIT=256;
    private final Map<UUID,Window> windows=new HashMap<>();
    private long serial;
    private int rejected;
    private static final class Window {
        final String preset;
        final int entity;
        final long request, until;
        final long serial;
        int frames;
        float body, yaw, pitch, walk, speed, head, golem, firstAge;
        float frozenDelta=-1, displayAge;
        int skipped;
        boolean finished;
        Window(String preset,int entity,int ms,long now,long sequence) {
            this.preset=preset;this.entity=entity;request=now;until=now+1_000_000L*ms;serial=sequence;
        }
        void capture(LivingEntityRenderState state) {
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
        void resume(LivingEntityRenderState state,long now) {
            if(frames==0)return;
            // Vanilla animation inputs come from the still-running game. Rejoin them
            // from the held frame without copying stored transforms into the world.
            float t=Math.clamp((now-until)/250_000_000f,0,1);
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
    boolean active() { return !windows.isEmpty(); }
    void clear(String id) {
        if (id.equals("*")) { windows.clear();serial=0;rejected=0; }
        else windows.values().removeIf(w->w.preset.equals(id));
    }
    boolean request(String id,UUID key,int ms) {
        if (ms<1 || ms>200) return false;
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if (level==null || !(ClientAccess.entity(level,key) instanceof LivingEntity entity)
                || entity instanceof Player || !entity.isAlive() || entity.isInvisible() || entity.isSpectator()) {
            rejected++;return true;
        }
        long now=System.nanoTime();
        var last=windows.get(key);
        if (last!=null && last.entity==entity.getId() && now-last.until<0 || last==null && windows.size()>=LIMIT) {
            rejected++;return true;
        }
        windows.put(key,new Window(id,entity.getId(),ms,now,++serial));
        return true;
    }
    void tick() {
        if (windows.isEmpty())return;
        var level=Minecraft.getInstance().level;
        long now=System.nanoTime();
        windows.entrySet().removeIf(entry->{
            var value=entry.getValue();
            if (level==null || now-value.until>=800_000_000L) return true;
            var entity=ClientAccess.entity(level,entry.getKey());
            return entity==null || entity.getId()!=value.entity || !entity.isAlive() || entity.isInvisible() || entity.isSpectator();
        });
    }
    boolean skip(LivingModel actor) {
        var window=windows.get(actor.target);
        if (window==null || window.entity!=actor.entityId || System.nanoTime()-window.until>=0) {
            actor.heldPartial=-1;
            return false;
        }
        window.skipped++;
        if(window.frozenDelta<0)window.frozenDelta=actor.holdFrom(0);
        actor.heldPartial=window.frozenDelta;
        return true;
    }
    void extract(LivingEntity entity,LivingEntityRenderState state,LivingModel model) {
        if (windows.isEmpty()) return;
        var window=windows.get(entity.getUUID());
        if (window==null || window.entity!=entity.getId() || entity.isInvisible() || !entity.isAlive()) return;
        long now=System.nanoTime();
        if (now-window.until<0) {
            window.capture(state);
            if (model!=null) {
                if (window.frozenDelta<0) window.frozenDelta=model.holdFrom(state.partialTick);
                model.heldPartial=window.frozenDelta;
            }
        } else {
            window.finished=true;
            if(model==null) window.resume(state,now);
            else window.displayAge=state.ageInTicks;
        }
    }
    JsonObject describe() {
        var out=new JsonObject();
        out.addProperty("accepted",serial);out.addProperty("rejected",rejected);
        var current=new JsonObject();
        for(var entry:windows.entrySet()) {
            var w=entry.getValue();
            var a=new JsonObject();
            a.addProperty("id",w.preset);a.addProperty("serial",w.serial);
            a.addProperty("duration-ms",(w.until-w.request)/1_000_000);
            a.addProperty("frames",w.frames);a.addProperty("skips",w.skipped);
            a.addProperty("held",!w.finished && System.nanoTime()-w.until<0);
            a.addProperty("released",w.finished);a.addProperty("age",w.displayAge);
            a.addProperty("first",w.firstAge);
            current.add(entry.getKey().toString(),a);
        }
        out.add("actors",current);
        return out;
    }
}
