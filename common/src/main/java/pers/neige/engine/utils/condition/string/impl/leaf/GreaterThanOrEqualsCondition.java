package pers.neige.engine.utils.condition.string.impl.leaf;

import lombok.AllArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class GreaterThanOrEqualsCondition implements StringCondition {
    private final double value;
    public static @NonNull StringCondition compile(@NonNull String value) { return GreaterThanCondition.numeric(value, 1); }
    @Override public boolean test(@NonNull String input) { return GreaterThanCondition.number(input) >= value; }
}
