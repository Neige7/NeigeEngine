package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** One pending calculation and one complete observation per environment session. */
final class FogFrame {
    private @Nullable Object pending;
    private long pendingFrame, originalFrame, frame;
    private float pendingStart, pendingEnd, originalStart, originalEnd, start, end;
    private int pendingColor, originalColor, color;

    synchronized void capture(@NonNull Object fog, long frame, float start, float end, int color) {
        pending = fog;
        pendingFrame = frame;
        pendingStart = start;
        pendingEnd = end;
        pendingColor = color;
    }

    synchronized void draw(@NonNull Object fog, long frame, float start, float end, int color) {
        this.frame = frame;
        this.start = start;
        this.end = end;
        this.color = color;
        // Each camera extraction creates a distinct FogData.
        originalFrame = pending == fog && pendingFrame == frame ? pendingFrame : 0;
        originalStart = originalFrame == 0 ? 0 : pendingStart;
        originalEnd = originalFrame == 0 ? 0 : pendingEnd;
        originalColor = originalFrame == 0 ? 0 : pendingColor;
        if (pending == fog) pending = null;
    }

    synchronized void write(@NonNull JsonObject result) {
        result.addProperty("fog-original-frame", originalFrame);
        result.addProperty("fog-original-start", originalStart);
        result.addProperty("fog-original-end", originalEnd);
        result.addProperty("fog-original-color", originalColor);
        result.addProperty("fog-frame", frame);
        result.addProperty("fog-start", start);
        result.addProperty("fog-end", end);
        result.addProperty("fog-color", color);
    }
}
