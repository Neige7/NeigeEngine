package pers.neige.engine.client.map;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;
import lombok.NonNull;

/** Direct-mapped rolling grid. A coordinate tag prevents stale pixels after movement or teleport. */
final class SurfaceGrid {
    final int radius, side, capacity, budget;
    private final long @NonNull [] coordinates;
    private final int @NonNull [] colors;
    private int cursor;
    int x, z, last, cached;
    long sampled;

    SurfaceGrid(int radius, int budget) {
        this.radius = Math.clamp(radius, 8, 48);
        this.budget = Math.clamp(budget, 16, 256);
        side = this.radius * 2 + 1;
        capacity = side * side;
        coordinates = new long[capacity];
        colors = new int[capacity];
        Arrays.fill(coordinates, Long.MIN_VALUE);
        cursor = capacity / 2;
    }

    private int slot(int x, int z) {
        return Math.floorMod(z, side) * side + Math.floorMod(x, side);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    int color(int x, int z) {
        int index = slot(x, z);
        return coordinates[index] == key(x, z) ? colors[index] : 0;
    }

    boolean tick(int x, int z, @NonNull IntBinaryOperator sample) {
        boolean changed = this.x != x || this.z != z;
        this.x = x;
        this.z = z;
        for (last = 0; last < budget; last++) {
            int px = x + cursor % side - radius;
            int pz = z + cursor / side - radius;
            cursor = (cursor + 1) % capacity;
            int index = slot(px, pz);
            int next = sample.applyAsInt(px, pz);
            if (next != 0) sampled++;
            if (coordinates[index] == key(px, pz) && colors[index] == next) continue;
            changed = true;
            if (colors[index] != 0) cached--;
            if (next != 0) cached++;
            coordinates[index] = key(px, pz);
            colors[index] = next;
        }
        return changed;
    }
}
