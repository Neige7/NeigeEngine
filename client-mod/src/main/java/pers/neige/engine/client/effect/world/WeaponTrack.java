package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.network.WeaponActionCommand;

/** Tick-owned timeline. Sampling the same pose for a mesh, locator and item never fires a cue. */
final class WeaponTrack {
    private long sequence;
    private int swing = -1;
    private int start, lastUse;
    private long cursor;
    private int strikes, charges, releases, cancels;
    int events;
    private @Nullable UUID projectile;
    private WeaponActions.@Nullable Choice action, chargedRelease;
    private String phase = "", hand = "", item = "", rule = "";

    boolean swing(int tick) {
        if (tick < 0 || tick == swing) return false;
        swing = tick;
        return true;
    }

    boolean accept(WeaponActionCommand command, String equipped) {
        if (command.sequence() <= sequence) return false;
        sequence = command.sequence();
        // Consume out-of-date draws without caching a release for a different item.
        // A thrown or broken weapon may already be absent when release or cancel arrives.
        return !"charge".equals(command.phase()) || command.item().equals(equipped);
    }

    boolean active() { return !phase.isEmpty(); }
    boolean charging() { return phase.equals("charge"); }
    String describeRule() { return rule; }
    boolean striking() { return phase.equals("strike"); }
    String hand() { return hand; }
    String item() { return item; }

    WeaponActions.@Nullable Choice cachedRelease(WeaponActionCommand command) {
        return charging() && command.phase().equals("release") && item.equals(command.item())
            && hand.equals(command.hand()) ? chargedRelease : null;
    }

    void begin(String phase, String hand, String item, int age, WeaponActions.Choice action,
               WeaponActions.@Nullable Choice release, @Nullable UUID projectile) {
        this.action = action;
        this.chargedRelease = release;
        this.phase = phase;
        this.hand = hand;
        this.item = item;
        this.rule = action.id();
        lastUse = start = age;
        cursor = -1;
        switch (phase) {
            case "charge" -> charges++;
            case "strike" -> strikes++;
            case "release" -> {
                releases++;
                this.projectile = projectile;
            }
        }
    }

    boolean beginCharge(String hand, String item, int age, WeaponActions.@Nullable Choice draw,
                        WeaponActions.@Nullable Choice release) {
        if (draw == null && release == null) return false;
        action = draw;
        chargedRelease = release;
        phase = "charge";
        this.hand = hand;
        this.item = item;
        rule = draw == null ? release.id() : draw.id();
        lastUse = start = age;
        cursor = -1;
        charges++;
        return true;
    }

    void stop(boolean cancel) {
        if (cancel && charging()) cancels++;
        action = chargedRelease = null;
        phase = hand = item = rule = "";
    }

    boolean abandoned(int age, boolean using) {
        if (!charging()) return false;
        if (using) lastUse = age;
        // Allow equipment metadata and the custom release to arrive on different ticks.
        return age - lastUse >= 6;
    }

    boolean expired(int age) {
        // The hard limit also applies when a release-only rule has no charge clip.
        return charging() ? age - start >= 72000 : action != null && cursor >= length();
    }

    private long length() { return Math.round(action.clip().duration() * 1000000d); }

    void advance(int age, Consumer<AnimationClip.Cue> fire) {
        if (action == null) return;
        long end = Math.min((long) (age - start) * 50000, length());
        if (end <= cursor) return;
        long previous = cursor;
        cursor = end;
        action.clip().eventsBetween(previous, end, fire);
    }

    List<PlayerMotion.Sample> sample(List<PlayerMotion.Sample> layers, float age) {
        if (action == null) return layers;
        val result = new ArrayList<PlayerMotion.Sample>(layers.size() + 1);
        result.addAll(layers);
        val time = Math.min(action.clip().duration(), Math.max(0, (age - start) / 20f));
        result.add(new PlayerMotion.Sample(action.name(), action.clip(), time, 1, PlayerMotion.Mode.OVERRIDE, 0, null, null));
        return List.copyOf(result);
    }

    void describe(JsonObject data) {
        data.addProperty("weapon-phase", phase);
        data.addProperty("weapon-phase-rule", rule);
        data.addProperty("weapon-phase-clip", action == null ? "" : action.name());
        data.addProperty("weapon-sequence", sequence);
        data.addProperty("weapon-strikes", strikes);
        data.addProperty("weapon-charges", charges);
        data.addProperty("weapon-releases", releases);
        data.addProperty("weapon-cancels", cancels);
        data.addProperty("weapon-projectile", projectile == null ? "" : projectile.toString());
        data.addProperty("weapon-events", events);
    }
}
