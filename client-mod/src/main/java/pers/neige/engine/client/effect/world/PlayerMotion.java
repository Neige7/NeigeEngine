package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;

/** Optional named player tracks. Only the compiled profile is shared between actors. */
final class PlayerMotion {
    enum Mode { ADD, REPLACE, FALLBACK, OVERRIDE, PARALLEL }

    record Sample(String name, AnimationClip clip, float time, float weight, Mode mode,
                  float previousWeight, @Nullable AnimationClip incoming, @Nullable BoneBlend transition) {
        boolean legacy() { return mode == Mode.ADD || mode == Mode.REPLACE; }
    }
    private record Cue(float time, Molang.Expression script) {}
    record Profile(int version, Map<String, AnimationClip> clips, List<String> low, List<String> high,
                   Map<String, List<Cue>> timelines) {
        boolean hasScripts() { return !timelines.isEmpty(); }
    }

    private static List<String> parallel(Map<String, AnimationClip> clips, String prefix) {
        val result = new ArrayList<String>();
        for (int i = 0; i < 8; i++) {
            String name = prefix + i;
            if (clips.containsKey(name) && !clips.get(name).bones().isEmpty()) result.add(name);
        }
        return List.copyOf(result);
    }

    static Profile read(JsonObject data, Map<String, AnimationClip> clips, Set<String> inputs) {
        if (!data.has("version") || !data.keySet().stream().allMatch(k -> k.equals("version") || k.equals("timelines"))) {
            throw new IllegalArgumentException("Motion version");
        }
        float version = AnimationClip.number(data.get("version"));
        if (version != 1 && version != 2) throw new IllegalArgumentException("Motion version");
        val events = new java.util.HashMap<String, List<Cue>>();
        int budget = 128;
        if (data.has("timelines")) for (val entry : data.getAsJsonObject("timelines").entrySet()) {
            val name = entry.getKey();
            val clip = clips.get(name);
            if (clip == null || !name.startsWith("swing")) throw new IllegalArgumentException("Motion timeline");
            val list = new ArrayList<Cue>();
            for (val row : entry.getValue().getAsJsonObject().entrySet()) {
                float at = Float.parseFloat(row.getKey());
                if (!(at >= 0 && at <= clip.duration())) throw new IllegalArgumentException("Motion time");
                for (val script : row.getValue().getAsJsonArray()) {
                    if (--budget < 0 || list.size() >= 32) throw new IllegalArgumentException("Motion script limit");
                    list.add(new Cue(at, Molang.compile(script.getAsString())));
                }
            }
            list.sort(Comparator.comparingDouble(Cue::time));
            events.put(name, List.copyOf(list));
        }
        for (val list : events.values()) for (val cue : list) inputs.addAll(cue.script.inputs());
        return new Profile((int) version, Map.copyOf(clips), parallel(clips, "pre_parallel"), parallel(clips, "parallel"),
            Map.copyOf(events));
    }

    private final Profile profile;
    private final Slot right = new Slot(), left = new Slot(), action = new Slot();
    private int swingTick = -1, cueIndex;
    private final boolean ysmGrips;

    final @Nullable PlayerControllers controllers;

    PlayerMotion(Profile profile) { this(profile, null); }

    PlayerMotion(Profile profile, PlayerControllers.@Nullable Profile controls) { this(profile, controls, false); }

    PlayerMotion(Profile profile, PlayerControllers.@Nullable Profile controls, boolean ysmGrips) {
        this.ysmGrips = ysmGrips;
        this.profile = profile;
        if (controls != null && profile.version != 2) throw new IllegalArgumentException("Controllers need motion v2");
        controllers = controls == null ? null : new PlayerControllers(controls);
    }

    int version() { return profile.version; }

    private boolean has(String name) {
        val clip = profile.clips.get(name);
        return clip != null && !clip.bones().isEmpty();
    }

    @Nullable String special(LivingEntity living, PlayerSignals.@Nullable Flight remote) {
        if (living.isSleeping() && has("sleep")) return "sleep";
        if (living.isAutoSpinAttack() && has("riptide")) return "riptide";
        if (living.isFallFlying() && has("elytra_fly")) return "elytra_fly";
        if (living.isPassenger()) return null;
        boolean flying = remote != null ? remote.flying() : living instanceof Player player && player.getAbilities().flying;
        if (flying && has("fly")) return "fly";
        if (living.onClimbable()) {
            double dy = living.getY() - living.yo;
            String name = dy > .001 ? "ladder_up" : dy < -.001 ? "ladder_down" : "ladder_stillness";
            if (has(name)) return name;
        }
        if (living.isCrouching() && Math.hypot(living.getX() - living.xo, living.getZ() - living.zo) <= .003
            && has("sneaking")) return "sneaking";
        if (living.isInWater() && !living.isSwimming() && has("swim_stand")) return "swim_stand";
        return null;
    }

    private static String kind(String path, boolean charged) {
        if (charged && path.equals("crossbow")) return "charged_crossbow";
        if (path.equals("trident")) return "spear";
        if (path.equals("splash_potion") || path.equals("lingering_potion")) return "throwable_potion";
        int split = path.lastIndexOf('_');
        if (split < 0) return path;
        String tool = path.substring(split + 1);
        return switch (tool) {
            case "sword", "axe", "pickaxe", "hoe", "shovel", "spear" -> tool;
            default -> path;
        };
    }

    String select(String prefix, String id, String use, boolean charged) {
        String exact = prefix + "$" + id;
        if (has(exact)) return exact;
        String type = prefix + ":" + kind(id.substring(id.indexOf(':') + 1), charged);
        if (has(type)) return type;
        if (!use.isEmpty() && has(prefix + ":" + use)) return prefix + ":" + use;
        if (prefix.equals("swing") && has("swing_hand")) return "swing_hand";
        return has(prefix) ? prefix : "";
    }

    private String choose(String prefix, ItemStack item) {
        if (item.isEmpty() && prefix.startsWith("hold_")) return "";
        val key = BuiltInRegistries.ITEM.getKey(item.getItem());
        String use = prefix.startsWith("use_") ? item.getUseAnimation().name().toLowerCase(Locale.ROOT) : "";
        return select(prefix, key == null ? "" : key.toString(), use,
            prefix.startsWith("hold_") && item.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(item));
    }

    private static final class Slot {
        private String name = "";
        private int start;
        private String outgoing = "";
        private int previousStart, changed;
        private float previousWeight;

        void set(String next, int age, boolean restart) {
            if (name.equals(next) && !restart) return;
            outgoing = restart ? "" : name;
            previousStart = start;
            previousWeight = Math.min(1, (age - start) / 2f);
            changed = start = age;
            name = next;
        }
    }

    void advance(LivingEntity living, boolean attack, boolean automatic, int age,
                 @Nullable Molang.Query query, @Nullable Molang.Variables variables) {
        boolean leftHanded = living.getMainArm() == HumanoidArm.LEFT;
        boolean active = automatic && living.isAlive() && living.hurtTime == 0 && !living.isSleeping();
        right.set(active ? choose("hold_mainhand", leftHanded ? living.getOffhandItem() : living.getMainHandItem()) : "", age, false);
        left.set(active ? choose("hold_offhand", leftHanded ? living.getMainHandItem() : living.getOffhandItem()) : "", age, false);
        String use = "";
        if (active && living.isUsingItem()) {
            boolean off = (living.getUsedItemHand() == InteractionHand.OFF_HAND) != leftHanded;
            use = choose(off ? "use_offhand" : "use_mainhand", living.getUseItem());
        }
        String swing = "";
        int tick = -1;
        if (active && attack) {
            tick = ((SwingTracker) living).neigeengine$swingTick();
            val hand = living.getCurrentSwing().hand();
            boolean off = (hand == InteractionHand.OFF_HAND) != leftHanded;
            swing = choose(off ? "swing_offhand" : "swing", living.getItemInHand(hand));
        }
        update(age, active, use, swing, tick, query, variables);
    }

    void update(int age, boolean active, String use, String swing, int tick,
                @Nullable Molang.Query query, @Nullable Molang.Variables variables) {
        if (!swing.isEmpty() && swingTick != tick) {
            swingTick = tick;
            action.set(swing, age, true);
            cueIndex = 0;
        }
        boolean swinging = action.name.startsWith("swing");
        if (swinging && active) {
            float elapsed = (age - action.start) / 20f;
            val cues = profile.timelines.get(action.name);
            if (cues != null && query != null && variables != null && cueIndex < cues.size()
                && cues.get(cueIndex).time <= elapsed) {
                val context = new Molang.Context(query, variables);
                while (cueIndex < cues.size() && cues.get(cueIndex).time <= elapsed) {
                    val cue = cues.get(cueIndex++);
                    context.time = cue.time;
                    cue.script.eval(context);
                }
                context.publish();
            }
            if (elapsed < profile.clips.get(action.name).duration() && (use.isEmpty() || !swing.isEmpty())) return;
        }
        action.set(active ? use : "", age, false);
        if (ysmGrips && active) {
            if (use.equals("use_mainhand:bow")) settle(right, "hold_mainhand:bow", age);
            if (use.equals("use_offhand:bow")) settle(left, "hold_offhand:bow", age);
        }
    }

    // A zero-scale marker should stay invisible even during the two-tick
    // crossfade from a different item, whose marker normally has unit scale.
    boolean hiddenBow(boolean rightArm, float age) {
        var slot = rightArm ? right : left;
        if (!ysmGrips || age - slot.start >= 2 || !slot.name.equals(rightArm ? "hold_mainhand:bow" : "hold_offhand:bow"))
            return false;
        var marker = profile.clips.get(slot.name).bones().get(rightArm ? "RightHandLocator" : "LeftHandLocator");
        if (marker == null || !marker.scale().defined() || marker.scale().expressions() != null) return false;
        var scale = new org.joml.Vector3f();
        marker.scale().sample((age - slot.start) / 20, scale);
        return scale.lengthSquared() == 0;
    }

    // Starting a draw consumes the equip intro. A short shot must never put the
    // bow back into the hidden or offset part of the still-running equip clip.
    private void settle(Slot slot, String name, int age) {
        if (!slot.name.equals(name)) return;
        var clip = profile.clips.get(name);
        if (!clip.loop()) slot.start = Math.min(slot.start, age - (int) Math.ceil(clip.duration() * 20));
    }

    private void add(List<Sample> samples, String name, float ticks, float weight, Mode mode) {
        if (name.isEmpty() || weight <= 0) return;
        val clip = profile.clips.get(name);
        samples.add(new Sample(name, clip, clip.time(ticks / 20f), Math.min(1, weight), mode, 0, null, null));
    }

    private void add(List<Sample> samples, Slot slot, float age) {
        val mode = version() == 2 ? Mode.OVERRIDE : Mode.REPLACE;
        boolean lowerBow = ysmGrips && slot == action && slot.name.isEmpty()
            && (slot.outgoing.equals("use_mainhand:bow") || slot.outgoing.equals("use_offhand:bow"));
        float progress = (age - slot.changed) / (lowerBow ? 5 : 2);
        float weight = slot.previousWeight * (1 - progress);
        if (!slot.outgoing.isEmpty() && weight > 0) {
            val clip = profile.clips.get(slot.outgoing);
            val next = progress > 0 && !slot.name.isEmpty() ? profile.clips.get(slot.name) : null;
            samples.add(new Sample(slot.outgoing, clip, clip.time((age - slot.previousStart) / 20f),
                Math.min(1, weight), mode, slot.previousWeight, next, null));
        }
        add(samples, slot.name, age - slot.start, (age - slot.start) / 2, mode);
    }

    @NonNull List<Sample> sample(float age) {
        val result = new ArrayList<Sample>(profile.low.size() + profile.high.size() + (controllers == null ? 6 : 11));
        for (val name : profile.low) add(result, name, age, 1, version() == 2 ? Mode.FALLBACK : Mode.ADD);
        add(result, right, age);
        add(result, left, age);
        add(result, action, age);
        for (val name : profile.high) add(result, name, age, 1, version() == 2 ? Mode.PARALLEL : Mode.ADD);
        if (controllers != null) controllers.sample(result, age);
        return List.copyOf(result);
    }

    JsonArray describe(float age) {
        val result = new JsonArray();
        for (val sample : sample(age)) if (!sample.name.isEmpty()) result.add(sample.name);
        return result;
    }
}
