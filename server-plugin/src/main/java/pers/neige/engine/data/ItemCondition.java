package pers.neige.engine.data;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import pers.neige.engine.utils.condition.item.ConditionContainer;
import pers.neige.engine.utils.condition.item.ConditionInstance;

/** Named item condition loaded from the plugin item-conditions directory. */
@Getter
@RequiredArgsConstructor
public final class ItemCondition implements ConditionContainer.InstanceOwner {
    private final @NonNull String id;
    private final @NonNull ConditionInstance conditionInstance;
    private final @NonNull Map<String, Object> raw;
}
