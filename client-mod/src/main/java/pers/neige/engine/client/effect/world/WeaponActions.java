package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCompound;

/** Optional one-shot overlays. Existing root/layer redirects have independent winners. */
final class WeaponActions {
    record Choice(String id, String name, AnimationClip clip, String trail) {}
    private record Rule(String id, String hand, ClientItemCondition item, String strike, String charge,
                        String release, String blade, String projectile) {}
    private final Map<String, List<Rule>> byModel = new HashMap<>();

    void load(@Nullable NbtCompound data) {
        byModel.clear();
        if (data == null) return;
        for (val id : data.values().keySet()) {
            val tag = data.getCompound(id);
            if (tag == null || tag.contains("bone")) continue;
            val model = tag.getString("model", "");
            val condition = tag.getCompound("item-condition");
            val inline = condition == null ? null : condition.toJava();
            if (model.isBlank() || tag.contains("item-condition") && (inline == null || inline.isEmpty())) continue;
            try {
                val expression = ItemRule.compile(inline, tag.getString("rule", ""));
                val rule = new Rule(id, tag.getString("hand", "any"), new ClientItemCondition(inline, null, expression, true),
                    tag.getString("strike", ""), tag.getString("charge", ""), tag.getString("release", ""),
                    tag.getString("strike-trail", ""), tag.getString("projectile-trail", ""));
                byModel.computeIfAbsent(model, key -> new ArrayList<>()).add(rule);
            } catch (IllegalArgumentException ignored) {
                // Invalid optional rules never disable another model.
            }
        }
    }

    boolean has(String model) { return byModel.containsKey(model); }

    @Nullable Choice select(String model, String phase, String hand, Predicate<ClientItemCondition> matches,
                            Function<String, @Nullable AnimationClip> resolve) {
        for (val rule : byModel.getOrDefault(model, List.of())) {
            if (!rule.hand.equals("any") && !hand.equals(rule.hand)) continue;
            val name = switch (phase) {
                case "strike" -> rule.strike;
                case "charge" -> rule.charge;
                case "release" -> rule.release;
                default -> "";
            };
            if (name.isBlank() || name.length() > 128 || !matches.test(rule.item)) continue;
            try {
                val clip = resolve.apply(name);
                if (clip == null || clip.loop() || !(clip.duration() >= 0.05f && clip.duration() <= 3600)) continue;
                val trail = "strike".equals(phase) ? rule.blade : "release".equals(phase) ? rule.projectile : "";
                return new Choice(rule.id, name, clip, trail);
            } catch (IllegalArgumentException ignored) {
                // Missing locators or clips allow a lower-priority rule to win.
            }
        }
        return null;
    }
}
