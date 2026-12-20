package pers.neige.engine.utils.condition.string.impl;

import lombok.AllArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class NotCondition implements StringCondition {
    private final @NonNull StringCondition child;
    public static @NonNull StringCondition compile(@NonNull StringCondition value) {
        if (value == TrueCondition.INSTANCE) return FalseCondition.INSTANCE;
        if (value == FalseCondition.INSTANCE) return TrueCondition.INSTANCE;
        return new NotCondition(value);
    }
    @Override public boolean test(@NonNull String input) { return !child.test(input); }
    @Override public void loadFragments(@NonNull java.util.Set<String> values) { child.loadFragments(values); }
}
