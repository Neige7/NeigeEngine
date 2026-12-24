package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import pers.neige.engine.common.nbt.NbtCompound;

record ItemPlacement(@NonNull String part, @NonNull Matrix4f transform) {
    static @NonNull ItemPlacement parse(@NonNull String name, @NonNull NbtCompound view) {
        val anchor = switch (name) {
            case "gui", "first-person", "third-person", "first-person-left", "third-person-left", "first-person-right", "third-person-right", "actor", "ground", "fixed", "head" -> "head";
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
            .scale((float) Math.clamp(view.getDouble("scale", 1), 0.001, 64))
            .scale(axis(view, "scale-x"), axis(view, "scale-y"), axis(view, "scale-z"))
            .translate(-number(view, "pivot-x"), -number(view, "pivot-y"), -number(view, "pivot-z"));
        if (!transform.isFinite()) throw new IllegalArgumentException("Invalid view transform");
        return new ItemPlacement(part, transform);
    }

    private static float axis(NbtCompound view, String key) {
        double size = view.getDouble(key, 1);
        if (!Double.isFinite(size) || size < 0.00001 || size > 64) throw new IllegalArgumentException("Invalid view axis");
        return (float) size;
    }

    private static float number(@NonNull NbtCompound view, @NonNull String key) {
        return (float) view.getDouble(key, 0);
    }

    private static float radians(@NonNull NbtCompound view, @NonNull String key) {
        return (float) Math.toRadians(number(view, key));
    }
}
