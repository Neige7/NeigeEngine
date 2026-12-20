package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCompound;

/** Resolve rules once per catalog. A selection retains only bounded winners, never live entities. */
final class EntityModelSelector {
    static final int RANGE = 64;
    static final int LIMIT = 32;
    private final @NonNull List<Rule> rules = new ArrayList<>();
    private final @NonNull Set<String> failed = new HashSet<>();
    private int ticks;

    record Rule(@NonNull String id, @NonNull String model, int priority, @NonNull EntityRule condition) {}

    record Match(@NonNull UUID target, int entityId, double distance, @NonNull Rule rule) implements Comparable<Match> {
        @Override public int compareTo(@NonNull Match other) {
            return compare(other.rule.priority, other.distance, other.entityId);
        }

        private int compare(int priority, double distance, int id) {
            if (rule.priority != priority) return Integer.compare(priority, rule.priority);
            if (this.distance != distance) return Double.compare(this.distance, distance);
            return Integer.compare(entityId, id);
        }
    }

    void load(@Nullable NbtCompound data, @Nullable NbtCompound definitions) {
        rules.clear();
        refresh();
        if (data == null || data.values().isEmpty()) return;
        if (data.values().size() > 128) throw new IllegalArgumentException("Too many entity model rules");
        Map<String, EntityCondition> named = definitions == null ? Map.of() : EntityCondition.readAll(definitions);
        for (val id : data.values().keySet()) {
            val entry = data.getCompound(id);
            if (id.isBlank() || entry == null || !entry.getBoolean("enabled", true)
                || entry.get("model") == null || !(entry.get("model").value() instanceof String model) || model.isBlank()
                || entry.contains("priority") && !(entry.get("priority").value() instanceof Integer)) continue;
            int priority = entry.getInt("priority", 0);
            if (priority < 0 || priority > 1024) continue;
            try {
                rules.add(new Rule(id, model, priority, EntityRule.fromNbt(entry, named)));
            } catch (IllegalArgumentException invalid) {
                // Reject the entire selector, including missing or malformed negated references.
            }
        }
        rules.sort(Comparator.comparingInt(Rule::priority).reversed().thenComparing(Rule::id));
    }

    int size() { return rules.size(); }
    boolean due() { return !rules.isEmpty() && ticks++ % 4 == 0; }
    void refresh() { ticks = 0; failed.clear(); }
    void reject(@NonNull String model) { failed.add(model); }
    boolean failed(@NonNull String model) { return failed.contains(model); }

    final class Selection {
        private final int limit;
        private final @NonNull TreeSet<Match> winners = new TreeSet<>();

        Selection(int available) {
            limit = Math.clamp(available, 0, LIMIT);
        }

        boolean competitive(int id, double distance) {
            return limit > 0 && !rules.isEmpty() && distance <= RANGE * RANGE
                && (winners.size() < limit || winners.last().compare(rules.get(0).priority, distance, id) > 0);
        }

        void offer(@NonNull UUID target, int id, double distance, @NonNull EntityView view) {
            for (val rule : rules) {
                if (winners.size() == limit && (limit == 0 || winners.last().compare(rule.priority, distance, id) <= 0)) return;
                if (!rule.condition.matches(view)) continue;
                // A missing resource keeps vanilla rendering, even if a lower rule also matches.
                if (failed(rule.model)) return;
                winners.add(new Match(target, id, distance, rule));
                if (winners.size() > limit) winners.pollLast();
                return;
            }
        }

        @NonNull Map<UUID, Match> winners() {
            val result = new LinkedHashMap<UUID, Match>();
            for (val match : winners) result.put(match.target, match);
            return result;
        }
    }
}
