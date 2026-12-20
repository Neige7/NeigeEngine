package pers.neige.engine.client.gui.tooltip;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.item.ItemStack;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.item.ItemComponentView;

@Getter
public final class TooltipMapping {
    private final @NonNull GuiData data;
    private final @NonNull Map<String, Object> inlineCondition;
    private final @NonNull String conditionId;
    private final @NonNull String rule;
    private final @Nullable ItemRule compiled;
    private final boolean modern;
    private final @NonNull ClientItemCondition matcher;

    public TooltipMapping(@NonNull GuiData data, @NonNull Map<String, Object> inlineCondition,
                          @NonNull String conditionId, @NonNull String rule) {
        this(data, inlineCondition, conditionId, rule, false);
    }

    TooltipMapping(@NonNull GuiData data, @NonNull Map<String, Object> inlineCondition,
                   @NonNull String conditionId, @NonNull String rule, boolean modern) {
        this.data = data;
        this.inlineCondition = inlineCondition;
        this.conditionId = conditionId;
        this.rule = rule;
        this.modern = modern;
        compiled = modern ? ItemRule.compile(inlineCondition, rule) : rule.isBlank() ? null : ItemRule.legacy(rule);
        matcher = new ClientItemCondition(inlineCondition, conditionId, compiled, modern);
    }

    public boolean matches(@NonNull ItemStack stack, @Nullable Map<String, Map<String, Object>> namedConditions) {
        return (!modern || namedConditions != null)
            && matches(ClientItemCondition.view(stack), new ClientItemCondition.Catalog(namedConditions));
    }

    boolean matches(@NonNull ItemComponentView view, @NonNull ClientItemCondition.Catalog catalog) {
        return matcher.matches(view, catalog);
    }
}
