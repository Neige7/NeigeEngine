package pers.neige.engine.client.effect.camera;

import com.google.gson.JsonObject;
import lombok.NonNull;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** A local, render-only response to a confirmed hit. Starting an animation never
 * produces an impact. Neither yaw nor the player input is written back. */
public final class CameraImpact {
    private CameraImpact() {}

    record Pulse(int duration, double pitch, double roll, double cycles, double damping) {
        Pulse {
            if (duration < 16 || duration > 1000 || !(Math.abs(pitch)<=8 && Math.abs(roll)<=8 &&
                    cycles>=0.1 && cycles<=10 && damping>=1 && damping<=8))
                throw new IllegalArgumentException("Invalid camera impact");
        }
        double envelope(double elapsed) {
            double u=elapsed/duration;
            if (!(u>=0 && u<1)) return 0;
            return Math.sin(u*cycles*2*Math.PI)*Math.pow(1-u,damping);
        }
    }
    private static @Nullable Pulse current;
    private static String active="", clip="";
    private static int actor=-1;
    private static long started, impact;
    private static boolean consumed, enabled=true;
    private static volatile int accepted, samples, dropped;
    private static volatile float lastPitch, lastRoll;
    private static java.util.Map<String,ContactCurve> timing=java.util.Map.of();
    private static float rawTime, displayTime;

    public static void configure(@Nullable NbtCompound catalog) {
        reset();
        timing=java.util.Map.of();
        if (catalog==null) return;
        var curves=new java.util.HashMap<String,ContactCurve>();
        for (String id:catalog.values().keySet()) {
            var p=catalog.getCompound(id);
            if (p==null || !p.contains("pose-cue-ms") || !p.getBoolean("per-target",false)) continue;
            String name=p.getString("linked-clip","");
            if (name.isBlank() || name.length()>128 || curves.size()>=512) throw new IllegalArgumentException("Invalid linked clip");
            var curve=new ContactCurve(p.getDouble("pose-speed",1),p.getDouble("pose-cue-ms",0),
                p.getDouble("pose-windup-ms",0),p.getDouble("pose-loss-ms",0),
                p.getDouble("pose-release-ms",100),p.getDouble("pose-return-ms",100));
            if (curves.putIfAbsent(name,curve)!=null) throw new IllegalArgumentException("Duplicate linked clip");
        }
        timing=java.util.Map.copyOf(curves);
    }

    public static float pose(int entityId,String name,float speed,float seconds) {
        if (!enabled || actor!=entityId || !clip.equals(name) || !Float.isFinite(seconds)) return seconds;
        var curve=timing.get(name);
        if (curve==null || Math.abs(speed-curve.speed())>0.02) return seconds;
        double elapsed=consumed ? (System.nanoTime()-impact)/1_000_000d : -1;
        rawTime=seconds;
        displayTime=(float)(curve.localTime(seconds*1000d,elapsed)/1000d);
        return displayTime;
    }

    public static void animation(int entityId, @NonNull String name) {
        var player=Minecraft.getInstance().player;
        if (player==null || entityId!=player.getId()) return;
        reset();
        actor=entityId;
        clip=name;
        started=System.nanoTime();
    }

    public static void reset() {
        stop("*");
        clip="";
        actor=-1;
        rawTime=displayTime=0;
        consumed=false;
    }

    public static void enable(boolean allow) {
        if (!allow) reset();
        enabled=allow;
    }

    public static void stop(@NonNull String id) {
        if ("*".equals(id) || id.equals(active)) {
            current=null;
            active="";
            lastPitch=lastRoll=0;
        }
    }

    static boolean matches(String required, String playing, long elapsedMs, int windowMs, boolean used) {
        return !used && !required.isEmpty() && playing.equals(required) && elapsedMs>=0 && elapsedMs<=windowMs;
    }

    public static boolean play(@NonNull String id, @NonNull NbtCompound preset) {
        var mc=Minecraft.getInstance();
        var key=preset.getString("match-clip","");
        var window=preset.getInt("window-ms",0);
        if (key.isBlank() || key.length()>128 || window<50 || window>5000) return false;
        var pulse=new Pulse(preset.getInt("duration-ms",0),preset.getDouble("pitch",0),
                preset.getDouble("roll",0),preset.getDouble("cycles",1),preset.getDouble("damping",2));
        long now=System.nanoTime();
        if (!enabled || mc.player==null || mc.player.getId()!=actor || !mc.player.isAlive()
                || mc.player.isSpectator() || mc.gui.screen()!=null ||
                !matches(key,clip,(now-started)/1_000_000L,window,consumed)) {
            dropped++;
            return true; // late acknowledgement, another clip, or accessibility opt-out
        }
        current=pulse;
        impact=now;
        active=id;
        consumed=true;
        accepted++;
        return true;
    }

    /** Run after the optional third-person controller has finalized its camera rotation. */
    public static boolean sample(@NonNull Camera camera) {
        var pulse=current;
        if (pulse==null) return false;
        var mc=Minecraft.getInstance();
        if (camera!=mc.gameRenderer.mainCamera()) return false;
        double elapsed=(System.nanoTime()-impact)/1_000_000d;
        if (elapsed>=pulse.duration || elapsed<0 || mc.player==null || mc.player!=camera.entity()
                || mc.player.getId()!=actor || mc.player.isSpectator() || !mc.player.isAlive()
                || mc.gui.screen()!=null) {
            stop("*");
            return false;
        }
        double scale=pulse.envelope(elapsed);
        lastPitch=(float)(pulse.pitch*scale);
        lastRoll=(float)(pulse.roll*scale);
        samples++;
        return true;
    }

    public static float pitch() { return lastPitch; }
    public static float roll() { return lastRoll; }

    public static @NonNull JsonObject state() {
        var json=new JsonObject();
        json.addProperty("id",active);
        json.addProperty("clip",clip);
        json.addProperty("pose-raw",rawTime);
        json.addProperty("pose-display",displayTime);
        json.addProperty("curves",timing.size());
        json.addProperty("accepted",accepted);
        json.addProperty("dropped",dropped);
        json.addProperty("samples",samples);
        json.addProperty("pitch",lastPitch);
        json.addProperty("roll",lastRoll);
        json.addProperty("enabled",enabled);
        return json;
    }
}
