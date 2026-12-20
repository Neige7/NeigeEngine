package pers.neige.engine.client.gui.overlay;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.entity.ClientEntityView;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiOverlayData;
import pers.neige.engine.common.nbt.NbtCompound;

/** Client-owned, display-only instances of the same GUI used by ordinary projected overlays. */
public final class HealthBars {
    private record Rule(@NonNull String id, @NonNull String type, @NonNull NbtCompound settings,
                        @NonNull GuiData gui, int priority, int range, @NonNull Predicate<EntityView> selector) {}

    private final @NonNull List<Rule> rules = new ArrayList<>();
    private final @NonNull Map<Integer, Bar> active = new LinkedHashMap<>();
    private @NonNull List<String> conditionIds = List.of();
    private int range, ticks, candidates, worldPriority, hudPriority;

    public void load(@Nullable NbtCompound data) {
        load(data, null);
    }

    public void load(@Nullable NbtCompound data, @Nullable NbtCompound conditions) {
        release();
        rules.clear();
        range = 0;
        worldPriority = hudPriority = -1;
        conditionIds = List.of();
        if (data == null) return;
        val named = HealthBarSelector.conditions(conditions);
        conditionIds = named.keySet().stream().sorted().toList();
        for (val id : data.values().keySet()) {
            val raw = data.getCompound(id);
            if (raw == null || raw.getCompound("gui") == null || raw.getCompound("colors") == null
                || raw.getCompound("colors").values().isEmpty() || rules.size() >= 32) continue;
            int radius = Math.clamp(raw.getInt("range", 24), 1, 64);
            try {
                val selector = HealthBarSelector.compile(raw, named);
                val gui = GuiData.fromNbt(raw.getCompound("gui"));
                if (gui.components().size() > 64) continue;
                val type = raw.getString("type", "world");
                int priority = raw.getInt("priority", 0);
                rules.add(new Rule(id, type, raw, gui, priority, radius, selector));
                if ("hud".equals(type)) hudPriority = Math.max(hudPriority, priority);
                else worldPriority = Math.max(worldPriority, priority);
            } catch (IllegalArgumentException invalid) {
                continue;
            }
            range = Math.max(range, radius);
        }
        rules.sort(Comparator.comparingInt(Rule::priority).reversed().thenComparing(Rule::id));
    }

    public void release() {
        for (val bar : active.values()) bar.gui.close();
        active.clear();
        candidates = 0;
        ticks = 0;
    }

    public boolean owns(@NonNull Entity entity) {
        val bar = active.get(entity.getId());
        return bar != null && bar.target == entity;
    }

    private static boolean visible(@NonNull Mob mob) {
        return !mob.isRemoved() && mob.isAlive() && !mob.isInvisible() && !mob.isSpectator();
    }

    void tick() {
        if (rules.isEmpty()) return;
        val mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            release();
            return;
        }
        if (ticks++ % 4 == 0) select(mc);
        for (var iterator = active.values().iterator(); iterator.hasNext();) {
            val bar = iterator.next();
            if (!visible(bar.target) || bar.target.level() != mc.level || bar.closed
                || bar.target.distanceToSqr(mc.player) > bar.rule.range * bar.rule.range) {
                bar.gui.close();
                iterator.remove();
            } else {
                bar.update();
                bar.gui.tick();
            }
        }
    }

    private void select(@NonNull Minecraft mc) {
        candidates = 0;
        val selection = new HealthBarSelector.Selection<Mob, Rule>();
        // Visit all intersecting sections, but never append the candidates to an unbounded result list.
        mc.level.getEntities(EntityTypeTest.<Entity, Mob>forClass(Mob.class),
            mc.player.getBoundingBox().inflate(range), mob -> {
                if (!visible(mob)) return false;
                val distance = mob.distanceToSqr(mc.player);
                if (distance > range * range) return false;
                candidates++;
                int id = mob.getId();
                if (!selection.competitive(id, distance, worldPriority, hudPriority)) return false;
                val view = ClientEntityView.of(mob);
                for (val rule : rules) {
                    if (distance > rule.range * rule.range || !rule.selector.test(view)) continue;
                    selection.offer(mob, rule, id, rule.priority, distance, "hud".equals(rule.type));
                    break;
                }
                return false;
            }, List.of());
        val selected = selection.winners();
        active.values().removeIf(bar -> {
            val match = selected.get(bar.target.getId());
            if (match != null && match.target() == bar.target && match.rule() == bar.rule) return false;
            bar.gui.close();
            return true;
        });
        selected.forEach((id, match) -> active.computeIfAbsent(id, ignored -> new Bar(match.target(), match.rule())));
    }

    void render(@NonNull GuiGraphicsExtractor graphics, float partial, @NonNull String type) {
        for (val bar : active.values()) {
            if (!type.equals(bar.rule.type) || !visible(bar.target)) continue;
            bar.gui.render(graphics, partial);
            if (bar.gui.isRenderable()) {
                bar.frames++;
                if (bar.animation.moving()) bar.animatedFrames++;
            }
        }
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        result.addProperty("rules", rules.size());
        result.addProperty("candidate-count", candidates);
        val ids = new JsonArray();
        conditionIds.forEach(ids::add);
        result.add("condition-ids", ids);
        val targets = new JsonObject();
        for (val bar : active.values()) {
            val data = JsonParser.parseString(bar.gui.stateJson()).getAsJsonObject();
            data.addProperty("rule", bar.rule.id);
            data.addProperty("health", bar.health);
            data.addProperty("max-health", bar.max);
            data.addProperty("bars", bar.animation.count());
            data.addProperty("fraction", bar.animation.fraction());
            data.addProperty("animating", bar.animation.moving());
            data.addProperty("frames", bar.frames);
            data.addProperty("animated-frames", bar.animatedFrames);
            data.addProperty("origin-x", bar.gui.getOriginX());
            data.addProperty("origin-y", bar.gui.getOriginY());
            targets.add(Integer.toString(bar.target.getId()), data);
        }
        result.add("targets", targets);
        return result;
    }

    private static final class Bar {
        private final @NonNull Mob target;
        private final @NonNull Rule rule;
        private final @NonNull HealthAnimation animation;
        private final @NonNull OverlayInstance gui;
        private @NonNull String name = "";
        private float health, max;
        private int frames, animatedFrames;
        private boolean closed;

        Bar(@NonNull Mob target, @NonNull Rule rule) {
            this.target = target;
            this.rule = rule;
            val config = rule.settings;
            animation = new HealthAnimation(Math.clamp(config.getInt("bars", 1), 1, 100),
                Math.max(0, config.getInt("health-per-bar", 0)), Math.clamp(config.getInt("animation-ticks", 12), 0, 60));
            val placement = new GuiOverlayData(rule.type, 0, config.getInt("hud-y", 12), target.getId(),
                0, 0, 0, 0, target.hasCustomName() ? 0.60 : 0.24, 0, 0, true, 6, 14, false);
            gui = new OverlayInstance(rule.type, rule.gui, NeigeEngineMod.actions(), () -> closed = true, placement);
            update();
            gui.open();
        }

        void update() {
            float hp = target.getHealth(), limit = target.getMaxHealth();
            val title = target.getName().getString();
            if (!animation.tick(hp, limit) && hp == health && limit == max && title.equals(name)) return;
            health = hp;
            max = limit;
            name = title;
            int count = animation.count();
            val palette = rule.settings.getCompound("colors");
            int index = Math.max(0, animation.total() - count);
            int color = palette.getInt(Integer.toString(index % palette.values().size()), 0xffea535b);
            int lower = count == 1 ? 0xff231f2c : palette.getInt(Integer.toString((index + 1) % palette.values().size()), 0xff42b8d1);
            int width = Math.clamp(rule.settings.getInt("bar-width", 160), 1, 1024);
            gui.updateVariables(new NbtCompound().putString("target-name", name)
                .putString("health", number(hp)).putString("max-health", number(limit))
                .putString("bars", Integer.toString(count)).putString("max-bars", Integer.toString(animation.total()))
                .putString("progress", Double.toString(animation.fraction()))
                .putString("bar-width", Integer.toString(width))
                .putString("fill-width", Long.toString(Math.round(width * animation.fraction())))
                .putString("bar-color", Integer.toString(color)).putString("next-color", Integer.toString(lower)));
        }

        private static @NonNull String number(float value) {
            return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
        }
    }
}
