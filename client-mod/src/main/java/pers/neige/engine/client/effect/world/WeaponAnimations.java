package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCompound;

/** The server sends rules in priority order. Each model and each layer has its own winner. */
final class WeaponAnimations {
    private record Rule(@NonNull String id, @NonNull String bone, @NonNull String hand,
                        @NonNull String attack, @NonNull String use, @NonNull ClientItemCondition item) {
        @NonNull String clip(boolean attacking) { return attacking ? attack : use; }
    }

    private final @NonNull Map<String, List<Rule>> byModel = new HashMap<>();

    void load(@Nullable NbtCompound data) {
        byModel.clear();
        if (data == null) return;
        for (val id : data.values().keySet()) {
            val tag = data.getCompound(id);
            if (tag == null) continue;
            val model = tag.getString("model", "");
            val condition = tag.getCompound("item-condition");
            val inline = condition == null ? null : condition.toJava();
            if (model.isBlank() || tag.contains("item-condition") && (inline == null || inline.isEmpty())) continue;
            try {
                val expression = ItemRule.compile(inline, tag.getString("rule", ""));
                val rule = new Rule(id, tag.getString("bone", ""), tag.getString("hand", "any"),
                    tag.getString("attack", ""), tag.getString("use", ""),
                    new ClientItemCondition(inline, null, expression, true));
                byModel.computeIfAbsent(model, ignored -> new ArrayList<>()).add(rule);
            } catch (IllegalArgumentException ignored) {
                // Do not let a malformed optional redirect disable other models.
            }
        }
    }

    boolean has(@NonNull String model) {
        return byModel.containsKey(model);
    }

    @NonNull Selection select(@NonNull String model, boolean attacking, @NonNull String hand,
                              @NonNull Predicate<String> automatic, @NonNull Predicate<ClientItemCondition> matches,
                              @NonNull Predicate<String> playable) {
        Map<String, Rule> selected = null;
        for (val rule : byModel.getOrDefault(model, List.of())) {
            val clip = rule.clip(attacking);
            if (clip.isBlank() || clip.length() > 128 || !rule.hand.equals("any") && !hand.equals(rule.hand)
                || selected != null && selected.containsKey(rule.bone) || !automatic.test(rule.bone)
                || !matches.test(rule.item) || !playable.test(clip)) continue;
            if (selected == null) selected = new HashMap<>();
            selected.put(rule.bone, rule);
        }
        return selected == null ? Selection.EMPTY : new Selection(hand, attacking, selected);
    }

    record Selection(@NonNull String hand, boolean attacking, @NonNull Map<String, Rule> selected) {
        static final @NonNull Selection EMPTY = new Selection("", false, Map.of());

        @Nullable String clip(@NonNull String bone) {
            val rule = selected.get(bone);
            return rule == null ? null : rule.clip(attacking);
        }

        void describe(@NonNull JsonObject data) {
            val root = selected.get("");
            data.addProperty("weapon-rule", root == null ? "" : root.id);
            data.addProperty("weapon-hand", hand);
            data.addProperty("weapon-action", selected.isEmpty() ? "" : attacking ? "attack" : "use");
            val layers = new JsonObject();
            selected.forEach((bone, rule) -> {
                if (!bone.isEmpty()) layers.addProperty(bone, rule.id);
            });
            data.add("weapon-layers", layers);
        }
    }
}
