package pers.neige.engine.client.effect.world;

import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** Extra locomotion keys are opt-in. A missing variant must leave existing presets untouched. */
final class ActorGait {
    private ActorGait() {}

    enum Heading { STILL, FORWARD, BACK, LEFT, RIGHT }

    static Heading heading(double dx, double dz, float yaw) {
        if (!(dx * dx + dz * dz > 0.00001)) return Heading.STILL;
        double a = Math.toRadians(yaw);
        double c = Math.cos(a), s = Math.sin(a);
        double f = dz * c - dx * s, l = dx * c + dz * s;
        if (Math.abs(l) > Math.abs(f)) return l > 0 ? Heading.LEFT : Heading.RIGHT;
        return f > 0 ? Heading.FORWARD : Heading.BACK;
    }

    static @Nullable String special(NbtCompound states, Heading h, boolean sprint, boolean passenger,
            boolean swim, boolean gliding, boolean flying, boolean crouching) {
        boolean moving = h != Heading.STILL;
        if (passenger && states.contains("ride")) {
            if (moving && sprint && states.contains("ride-sprint")) return "ride-sprint";
            if (moving && states.contains("ride-walk")) return "ride-walk";
            return "ride";
        }
        if (swim && states.contains("swim"))
            return moving && states.contains("swim-walk") ? "swim-walk" : "swim";
        if (gliding && states.contains("glide")) return "glide";
        if (flying && states.contains("fly")) {
            if (moving && sprint && states.contains("fly-sprint")) return "fly-sprint";
            if (moving && states.contains("fly-walk")) return "fly-walk";
            return "fly";
        }
        if (crouching && states.contains("sneak")) {
            if (h == Heading.BACK && states.contains("sneak-back")) return "sneak-back";
            if (moving && sprint && states.contains("sneak-sprint")) return "sneak-sprint";
            if (moving && states.contains("sneak-walk")) return "sneak-walk";
            return "sneak";
        }
        return null;
    }

    static String ground(NbtCompound states, Heading h, boolean sprint, String idle) {
        if (sprint && states.contains("sprint")) return states.getString("sprint", idle);
        if (h == Heading.STILL) return idle;
        String key = switch (h) {
            case BACK -> "walk-back";
            case LEFT -> "walk-left";
            case RIGHT -> "walk-right";
            default -> "walk";
        };
        return states.getString(states.contains(key) ? key : "walk", idle);
    }
}
