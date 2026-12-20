package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import pers.neige.engine.common.nbt.NbtCompound;

record ItemPlacement(@NonNull String part, @NonNull Matrix4f transform) {
    static @NonNull ItemPlacement parse(@NonNull String name, @NonNull NbtCompound view) {
        val anchor = switch (name) {
            case "gui", "first-person", "third-person", "ground", "fixed", "head" -> "head";
            case "chest" -> "body";
            case "legs", "feet" -> "both-legs";
            default -> throw new IllegalArgumentException("Unknown item view");
        };
        val part = view.getString("part", anchor);
        switch (part) {
            case "head", "body", "left-arm", "right-arm", "left-leg", "right-leg", "both-legs", "both-arms" -> {}
            default -> throw new IllegalArgumentException("Unknown attachment part");
        }
        val transform = new Matrix4f().translation(number(view, "x"), number(view, "y"), number(view, "z"))
            .rotateZYX(radians(view, "roll"), radians(view, "yaw"), radians(view, "pitch"))
            .scale((float) Math.clamp(view.getDouble("scale", 1), 0.001, 64));
        if (!transform.isFinite()) throw new IllegalArgumentException("Invalid view transform");
        return new ItemPlacement(part, transform);
    }

    private static float number(@NonNull NbtCompound view, @NonNull String key) {
        return (float) view.getDouble(key, 0);
    }

    private static float radians(@NonNull NbtCompound view, @NonNull String key) {
        return (float) Math.toRadians(number(view, key));
    }
}
