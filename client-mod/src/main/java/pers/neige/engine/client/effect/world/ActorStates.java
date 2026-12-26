package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** One sample per target tick. Reading the result never consumes it for other animation layers. */
final class ActorStates {
    enum Surface { GROUND, AIR, CLIMB, BLOCKED }

    private static final int PULSE = 6;
    private static final double EPSILON = 0.001;
    private final @NonNull Map<String, String> history = new HashMap<>();
    private @Nullable Surface previous;
    private int entityId, tick, motionTicks, healTicks;
    private double y;
    private float health, maxHealth;
    private boolean rising, leftGround;
    private @NonNull String motion = "";
    private int jumps, falls, lands, climbs, heals;

    static boolean enabled(@Nullable NbtCompound states, @Nullable NbtCompound layers) {
        if (configured(states)) return true;
        if (layers != null) for (val bone : layers.values().keySet()) {
            val layer = layers.getCompound(bone);
            if (layer != null && configured(layer.getCompound("state-clips"))) return true;
        }
        return false;
    }

    private static boolean configured(@Nullable NbtCompound states) {
        return states != null && (states.contains("jump") || states.contains("fall") || states.contains("land")
            || states.contains("climb") || states.contains("heal"));
    }

    @NonNull String motion() { return motion; }

    void reset() {
        previous = null;
        motion = "";
        motionTicks = healTicks = 0;
        rising = leftGround = false;
    }

    boolean sampled(int id, int now) {
        return previous != null && entityId == id && tick == now;
    }

    void sample(int id, int now, @NonNull Surface surface, double height, float hp, float max) {
        if (sampled(id, now)) return;
        if (entityId != id || now != tick + 1) reset();
        if (motionTicks > 0) motionTicks--;
        if (healTicks > 0) healTicks--;
        val increased = previous != null && health > 0 && hp > health && hp <= max
            && max == maxHealth && Float.isFinite(max);
        if (increased && !rising && healTicks == 0) {
            heals++;
            healTicks = PULSE;
        } else if (!(hp >= health && hp > 0 && max == maxHealth)) healTicks = 0;
        rising = increased;

        val dy = height - y;
        val next = switch (surface) {
            case BLOCKED -> "";
            case CLIMB -> "climb";
            case GROUND -> {
                if (previous == Surface.AIR && (dy < -EPSILON || !motion.isEmpty())) yield "land";
                yield motionTicks > 0 && "land".equals(motion) ? "land" : "";
            }
            case AIR -> {
                if ((previous == Surface.GROUND || leftGround) && dy > EPSILON) yield "jump";
                if ((previous == Surface.GROUND || previous == Surface.AIR) && dy < -EPSILON) yield "fall";
                if ("fall".equals(motion) && dy <= EPSILON || motionTicks > 0 && "jump".equals(motion)) yield motion;
                yield "";
            }
        };
        if (!next.equals(motion)) {
            motion = next;
            motionTicks = PULSE;
            switch (motion) {
                case "jump" -> jumps++;
                case "fall" -> falls++;
                case "land" -> lands++;
                case "climb" -> climbs++;
            }
        }
        // A remote entity's ground flag may change one tick before its position interpolates.
        leftGround = previous == Surface.GROUND && surface == Surface.AIR && Math.abs(dy) <= EPSILON;
        previous = surface;
        entityId = id;
        tick = now;
        y = height;
        health = hp;
        maxHealth = max;
    }

    @Nullable String choose(@NonNull NbtCompound states, boolean primary) {
        val key = healTicks > 0 && states.contains("heal") ? "heal" : motion;
        if (key.isEmpty()) return null;
        val name = states.getString(key, "");
        if (name.isEmpty()) return null;
        if (primary) history.put(key, name);
        return name;
    }

    void describe(@NonNull JsonObject item) {
        item.addProperty("motion-state", motion);
        item.addProperty("healing", healTicks > 0);
        val counts = new JsonObject();
        counts.addProperty("jump", jumps);
        counts.addProperty("fall", falls);
        counts.addProperty("land", lands);
        counts.addProperty("climb", climbs);
        counts.addProperty("heal", heals);
        item.add("state-counts", counts);
        val names = new JsonObject();
        history.forEach(names::addProperty);
        item.add("state-history", names);
    }
}
