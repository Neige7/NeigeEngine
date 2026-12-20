package pers.neige.engine.utils.condition.string.impl;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class AllCondition implements StringCondition {
    private final @NonNull List<StringCondition> children;
    public static @NonNull StringCondition compile(@NonNull List<StringCondition> values) {
        for (val value : values) if (value == FalseCondition.INSTANCE) return FalseCondition.INSTANCE;
        if (values.isEmpty()) return TrueCondition.INSTANCE;
        return new AllCondition(values);
    }
    @Override public boolean test(@NonNull String input) {
        for (val child : children) if (!child.test(input)) return false;
        return true;
    }
    @Override public void loadFragments(@NonNull java.util.Set<String> values) { children.forEach(value -> value.loadFragments(values)); }
}
