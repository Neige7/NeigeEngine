package pers.neige.engine.client.gui.overlay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCompound;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HealthBarSelector {
    record Match<T, R>(@NonNull T target, @NonNull R rule, int id, int priority, double distance) {
        boolean outranks(int id, int priority, double distance) {
            if (this.priority != priority) return this.priority > priority;
            if (this.distance != distance) return this.distance < distance;
            return this.id < id;
        }
    }

    /** Keep only the winners, independent of the level's entity section iteration order. */
    static final class Selection<T, R> {
        private static final int WORLD_LIMIT = 12;
        private final @NonNull ArrayList<Match<T, R>> world = new ArrayList<>(WORLD_LIMIT);
        private @Nullable Match<T, R> hud;

        boolean competitive(int id, double distance, int worldPriority, int hudPriority) {
            return worldPriority >= 0 && (world.size() < WORLD_LIMIT || !world.get(world.size() - 1).outranks(id, worldPriority, distance))
                || hudPriority >= 0 && (hud == null || !hud.outranks(id, hudPriority, distance));
        }

        void offer(@NonNull T target, @NonNull R rule, int id, int priority, double distance, boolean overlay) {
            if (overlay) {
                if (hud == null || !hud.outranks(id, priority, distance)) {
                    hud = new Match<>(target, rule, id, priority, distance);
                }
                return;
            }
            if (world.size() == WORLD_LIMIT) {
                if (world.get(world.size() - 1).outranks(id, priority, distance)) return;
                world.remove(world.size() - 1);
            }
            int slot = world.size();
            while (slot > 0 && !world.get(slot - 1).outranks(id, priority, distance)) slot--;
            world.add(slot, new Match<>(target, rule, id, priority, distance));
        }

        @NonNull Map<Integer, Match<T, R>> winners() {
            val result = new LinkedHashMap<Integer, Match<T, R>>();
            for (val match : world) result.put(match.id, match);
            if (hud != null) result.put(hud.id, hud);
            return result;
        }
    }

    static @NonNull Map<String, EntityCondition> conditions(@Nullable NbtCompound data) {
        if (data == null) return Map.of();
        val result = new HashMap<String, EntityCondition>();
        for (val id : data.values().keySet()) {
            val raw = data.getCompound(id);
            if (raw == null) continue;
            try {
                EntityCondition.validateId(id);
                result.put(id, EntityCondition.fromNbt(raw));
            } catch (IllegalArgumentException invalid) {
                // Every reference to a missing condition is rejected, including negation.
            }
        }
        return Map.copyOf(result);
    }

    static @NonNull Predicate<EntityView> compile(@NonNull NbtCompound settings,
                                                  @NonNull Map<String, EntityCondition> named) {
        if (settings.contains("entity-condition") || settings.contains("rule")) {
            if (settings.contains("names") || settings.contains("entity-types")) {
                throw new IllegalArgumentException("Mixed health selectors");
            }
            return EntityRule.fromNbt(settings, named)::matches;
        }
        // Prior servers sent two compound key sets. Either one could select the target.
        val oldNames = settings.getCompound("names");
        val oldTypes = settings.getCompound("entity-types");
        if (oldNames == null || oldTypes == null || oldNames.values().isEmpty() && oldTypes.values().isEmpty()) {
            throw new IllegalArgumentException("Missing legacy health selector");
        }
        val names = Set.copyOf(oldNames.values().keySet());
        val types = Set.copyOf(oldTypes.values().keySet());
        val hostile = types.contains("hostile");
        val hasIds = types.size() > (hostile ? 1 : 0);
        return view -> hostile && view.hostile() || hasIds && types.contains(view.entityType())
            || !names.isEmpty() && names.contains(view.name());
    }
}
