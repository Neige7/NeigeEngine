package pers.neige.engine.client.effect.camera;

import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.mixin.CameraInputAccess;

/** Timed movement cues owned by one cutscene. Never change key bindings or player position. */
public final class CameraMovement implements AutoCloseable {
    private static @Nullable CameraMovement current;
    private final @NonNull Screen screen;
    private final @Nullable ClientLevel level;
    private final @Nullable LocalPlayer player;
    private final int @NonNull [] cues;
    private long started;
    private boolean closed, tail, running;

    public CameraMovement(@NonNull Screen screen, int @NonNull [] cues) {
        this.screen = screen;
        var mc = Minecraft.getInstance();
        level = mc.level;
        player = mc.player;
        this.cues = checked(cues);
    }

    static int @NonNull [] checked(int @NonNull [] source) {
        if ((source.length & 1) != 0 || source.length > 1024) throw new IllegalArgumentException("Movement cues");
        var copy = source.clone();
        for (int i = 0; i < copy.length; i += 2) {
            if (copy[i] < 0 || copy[i] > 3600000 || (i > 0 && copy[i] < copy[i - 2])
                    || copy[i + 1] < 0 || copy[i + 1] > 120000) {
                throw new IllegalArgumentException("Movement timing");
            }
        }
        return copy;
    }

    private boolean live() {
        var mc = Minecraft.getInstance();
        return !closed && player != null && mc.player == player && !player.isRemoved() && player.isAlive()
            && level != null && mc.level == level && (mc.gui.screen() == screen || tail && mc.gui.screen() == null);
    }

    /** Optional final timed cue on a natural transition only. Skipping calls close() instead. */
    public void complete(long duration) {
        tail = current == this && cues.length >= 2 && cues[cues.length - 2] == duration;
        if (!tail) close();
    }

    /** Schedule once when the GUI opens. A delayed video frame cannot delay a
     * movement cue. Resolve the latest cue on the input clock, including gaps. */
    public void start(long nanos) {
        if (running || closed || !live()) return;
        if (current != null && current != this) current.close();
        started = nanos;
        running = true;
        current = this;
    }

    static boolean holds(int @NonNull [] cues, long millis) {
        int lo = 0, hi = cues.length / 2;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cues[2 * mid] <= millis) lo = mid + 1;
            else hi = mid;
        }
        return lo > 0 && millis < (long) cues[lo * 2 - 2] + cues[lo * 2 - 1];
    }

    public static boolean locked() {
        var active = current;
        if (active == null) return false;
        if (!active.live()) { active.close(); return false; }
        boolean hold = holds(active.cues, (System.nanoTime() - active.started) / 1000000L);
        if (active.tail && !hold) active.close();
        return hold;
    }

    static void filter(@NonNull MovementInputUpdateEvent event) {
        if (locked() && event.getEntity() == Minecraft.getInstance().player) {
            var input = event.getInput();
            input.keyPresses = Input.EMPTY;
            ((CameraInputAccess) (Object) input).neigeengine$movement(Vec2.ZERO);
        }
    }

    static void clear() {
        if (current != null) current.close();
    }

    @Override public void close() {
        closed = true;
        if (current == this) current = null;
    }
}
