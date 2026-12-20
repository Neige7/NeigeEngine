package pers.neige.engine.utils.condition.string.impl;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class AnyNotCondition implements StringCondition {
    private final @NonNull List<StringCondition> children;
    public static @NonNull StringCondition compile(@NonNull List<StringCondition> values) { return new AnyNotCondition(values); }
    @Override public boolean test(@NonNull String input) {
        for (val child : children) if (!child.test(input)) return true;
        return false;
    }
}
