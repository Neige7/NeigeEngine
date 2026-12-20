package pers.neige.engine.client.gui.tooltip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.item.ItemComponentView;
import pers.neige.engine.utils.condition.string.ConditionFactory;
import pers.neige.engine.utils.condition.string.StringCondition;

/** One inline predicate per mapping. Named predicates belong to the current tooltip data packet. */
public final class ClientItemCondition {
    public static final class Catalog {
        private final @NonNull Map<String, Predicate<ItemComponentView>> conditions = new HashMap<>();

        public Catalog(@Nullable Map<String, Map<String, Object>> named) {
            if (named == null) return;
            named.forEach((id, raw) -> {
                if (raw != null && !raw.isEmpty()) conditions.put(id, compile(raw, false));
            });
        }
    }

    private final @Nullable Predicate<ItemComponentView> inline;
    private final @Nullable String conditionId;
    private final @Nullable ItemRule rule;
    private final boolean modern;

    public ClientItemCondition(@Nullable Map<String, Object> inline, @Nullable String conditionId,
                               @Nullable ItemRule rule, boolean modern) {
        this.inline = inline == null || inline.isEmpty() ? null : compile(inline, false);
        this.conditionId = conditionId;
        this.rule = rule;
        this.modern = modern;
    }

    public boolean matches(@NonNull ItemComponentView view, @NonNull Catalog catalog) {
        val named = catalog.conditions;
        val direct = modern && rule != null ? rule.directName() : null;
        // A missing reference must veto even a negated or short-circuited expression during reload.
        if (rule != null && direct == null && !named.keySet().containsAll(rule.names())) return false;
        try {
            if (direct != null) {
                val condition = named.get(direct);
                return condition != null && condition.test(view);
            }
            if (!modern) {
                if (inline != null && !inline.test(view)) return false;
                if (conditionId != null && !conditionId.isBlank()) {
                    val condition = named.get(conditionId);
                    if (condition == null || !condition.test(view)) return false;
                }
            }
            if (rule == null) return !modern;
            return rule.test(id -> {
                val condition = modern && id.equals("this") ? inline : named.get(id);
                return condition != null && condition.test(view);
            });
        } catch (RuntimeException ignored) {
            // A malformed optional tooltip rule must not break item rendering.
            return false;
        }
    }

    public static @NonNull ItemComponentView view(@NonNull ItemStack stack) {
        return new ItemComponentView(stack, () -> Minecraft.getInstance().level.registryAccess());
    }

    // One-shot compatibility methods for callers outside the rendering loop.
    public static boolean matches(@NonNull ItemComponentView view, @Nullable Map<String, Object> inline,
                                  @NonNull ItemRule rule, @NonNull Map<String, Map<String, Object>> named) {
        return new ClientItemCondition(inline, null, rule, true).matches(view, new Catalog(named));
    }

    public static boolean matches(@NonNull ItemStack item, @Nullable Map<String, Object> inline,
                                  @Nullable String conditionId, @Nullable String rule,
                                  @Nullable Map<String, Map<String, Object>> named) {
        return matches(view(item), inline, conditionId, rule, named);
    }

    public static boolean matches(@NonNull ItemComponentView view, @Nullable Map<String, Object> inline,
                                  @Nullable String conditionId, @Nullable String rule,
                                  @Nullable Map<String, Map<String, Object>> named) {
        try {
            return matchesLegacy(view, inline, conditionId, rule == null || rule.isBlank() ? null : ItemRule.legacy(rule), named);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    public static boolean matchesLegacy(@NonNull ItemComponentView view, @Nullable Map<String, Object> inline,
                                        @Nullable String conditionId, @Nullable ItemRule rule,
                                        @Nullable Map<String, Map<String, Object>> named) {
        return new ClientItemCondition(inline, conditionId, rule, false).matches(view, new Catalog(named));
    }

    private static @NonNull Predicate<ItemComponentView> compile(@Nullable Object raw, boolean any) {
        val checks = new ArrayList<Predicate<ItemComponentView>>();
        if (raw instanceof Iterable<?> list) {
            for (val child : list) checks.add(compile(child, false));
        } else if (raw instanceof Map<?, ?> config) {
            // "any" with a single map still requires all fields in that map.
            val plain = Boolean.TRUE.equals(flag(config.get("ignore-color")));
            for (val entry : config.entrySet()) {
                val key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
                val value = entry.getValue();
                switch (key) {
                    case "all" -> checks.add(compile(value, false));
                    case "any" -> checks.add(compile(value, true));
                    case "none" -> checks.add(compile(value, true).negate());
                    case "not", "any-not" -> checks.add(compile(value, false).negate());
                    case "nbt", "components", "index-lore" -> fields(checks, key, value, plain);
                    case "material", "name", "name-or-lore", "lore", "all-lore", "whole-lore", "amount", "damage" ->
                        checks.add(leaf(key, ConditionFactory.compile(value), plain));
                    default -> {
                        // Ignore unknown keys from newer servers.
                    }
                }
            }
        } else return view -> false;
        if (checks.size() == 1) return checks.get(0);
        val matchAny = any && raw instanceof Iterable<?>;
        return view -> {
            for (int i = 0; i < checks.size(); i++) {
                if (checks.get(i).test(view) == matchAny) return matchAny;
            }
            return !matchAny;
        };
    }

    private static @NonNull Predicate<ItemComponentView> leaf(@NonNull String key, @NonNull StringCondition condition,
                                                              boolean plain) {
        return switch (key) {
            case "material" -> view -> {
                val id = BuiltInRegistries.ITEM.getKey(view.getStack().getItem());
                return condition.test(id == null ? "AIR" : id.getPath().toUpperCase(Locale.ROOT));
            };
            case "name" -> view -> matches(view.name(plain), condition);
            case "name-or-lore" -> view -> matches(view.name(plain), condition) || lore(view.lore(plain), condition, false);
            case "lore", "all-lore" -> {
                val all = key.equals("all-lore");
                yield view -> lore(view.lore(plain), condition, all);
            }
            case "whole-lore" -> view -> {
                val lines = view.lore(plain);
                return !lines.isEmpty() && condition.test(String.join("\n", lines));
            };
            case "amount" -> view -> condition.test(Integer.toString(view.getStack().getCount()));
            case "damage" -> view -> condition.test(Integer.toString(view.getStack().getDamageValue()));
            default -> throw new IllegalArgumentException(key);
        };
    }

    private static boolean matches(@Nullable String value, @NonNull StringCondition condition) {
        return value != null && condition.test(value);
    }

    private static boolean lore(@NonNull List<String> lines, @NonNull StringCondition condition, boolean all) {
        if (lines.isEmpty()) return false;
        for (val line : lines) if (condition.test(line) != all) return !all;
        return all;
    }

    private static void fields(@NonNull List<Predicate<ItemComponentView>> checks, @NonNull String key,
                               @Nullable Object raw, boolean plain) {
        val components = key.equals("components");
        if (!(raw instanceof Map<?, ?> map) || components && map.isEmpty()) {
            checks.add(view -> false);
            return;
        }
        for (val entry : map.entrySet()) {
            val path = String.valueOf(entry.getKey());
            val value = entry.getValue();
            if (components && value instanceof Map<?, ?> field && field.containsKey("exists")) {
                val expected = field.size() == 1 ? flag(field.get("exists")) : null;
                checks.add(view -> expected != null && expected.equals(view.exists(path)));
            } else if (key.equals("index-lore")) {
                final int index;
                try {
                    index = Integer.parseInt(path);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                val condition = ConditionFactory.compile(value);
                checks.add(view -> {
                    val lines = view.lore(plain);
                    val resolved = index < 0 ? lines.size() + index : index;
                    return resolved >= 0 && resolved < lines.size() && condition.test(lines.get(resolved));
                });
            } else {
                val condition = ConditionFactory.compile(value);
                checks.add(view -> matches(components ? view.component(path) : view.nbt(path), condition));
            }
        }
    }

    private static @Nullable Boolean flag(@Nullable Object value) {
        if (value == null || value instanceof Boolean) return (Boolean) value;
        return switch (value.toString()) {
            case "1", "true" -> true;
            case "0", "false" -> false;
            default -> null;
        };
    }
}
