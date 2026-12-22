package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonObject;
import java.util.Arrays;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.flag;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.text;

/** Compact per-tick lookup for a vertical strip. Only interpolated frames need extra atlas rows. */
public record TextureTimeline(int height, int @NonNull [] frames, int @Nullable [] next, float @Nullable [] mix) {
    public int frame(int tick) { return next == null ? frames[Math.floorMod(tick, frames.length)] : Math.floorMod(tick, frames.length); }

    static @Nullable TextureTimeline read(@NonNull JsonObject data, int width, int height, float u, float v) {
        double count = (double) height * u / (v * width);
        int n = (int) Math.round(count);
        if (n < 2 || n > height || height % n != 0 || Math.abs(count - n) > .05) return null;
        val type = text(data, "frame_order_type", "loop");
        int duration = Integer.parseInt(text(data, "frame_time", "1"));
        val order = text(data, "frame_order", "").trim();
        if (order.length() > 32768 || duration <= 0) throw new IllegalArgumentException("invalid frame_time/order");
        boolean custom = "custom".equals(type) && !order.isEmpty();
        val entries = custom ? order.split("\\s+") : null;
        int length = custom ? entries.length : "back_and_forth".equals(type) ? 2 * n - 2 : n;
        val indices = new int[length];
        val durations = new int[length];
        int ticks = 0;
        for (int i = 0; i < length; i++) {
            int frame = i, time = duration;
            if (custom) {
                val pair = entries[i].split(":", -1);
                if (pair.length > 2) throw new IllegalArgumentException("invalid frame_order");
                frame = Integer.parseInt(pair[0]);
                if (pair.length == 2) time = Integer.parseInt(pair[1]);
            } else if ("backwards".equals(type)) frame = n - 1 - i;
            else if (i >= n) frame = 2 * n - 2 - i;
            if (frame < 0 || frame >= n || time <= 0 || time > 65536 - ticks) {
                throw new IllegalArgumentException("frame index/duration out of bounds");
            }
            indices[i] = frame;
            durations[i] = time;
            ticks += time;
        }
        boolean interpolate = flag(data, "frame_interpolate", false) && ticks != length;
        val frames = new int[ticks];
        val next = interpolate ? new int[ticks] : null;
        val mix = interpolate ? new float[ticks] : null;
        int at = 0;
        for (int i = 0; i < length; i++) {
            int time = durations[i];
            Arrays.fill(frames, at, at + time, indices[i]);
            if (interpolate) {
                Arrays.fill(next, at, at + time, indices[(i + 1) % length]);
                for (int t = 0; t < time; t++) mix[at + t] = (float) t / time;
            }
            at += time;
        }
        return new TextureTimeline(height / n, frames, next, mix);
    }

    public static int blend(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255, y = b >>> shift & 255;
            result |= Math.round(x + (y - x) * t) << shift;
        }
        return result;
    }
}
