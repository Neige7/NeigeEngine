package pers.neige.engine.data;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

/** Legacy mappings retain the old material constraint. New IDs only identify a rule. */
@Getter
@RequiredArgsConstructor
public final class TooltipRule {
    private final boolean legacy;
    private final @NonNull String itemId;
    private final @NonNull String guiId;
    private final @NonNull String conditionId;
    private final @NonNull Map<String, Object> inlineCondition;
    private final @NonNull String rule;

    public TooltipRule(@NonNull String itemId, @NonNull String guiId, @Nullable String conditionId,
                       @Nullable Map<String, Object> inlineCondition, @Nullable String rule) {
        this(true, itemId, guiId, conditionId == null ? "" : conditionId, inlineCondition == null ? Map.of() : inlineCondition,
            rule == null ? "" : rule);
    }
}
