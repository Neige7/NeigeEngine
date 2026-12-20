package pers.neige.engine.utils.condition.string.impl.leaf;

import lombok.NonNull;
import lombok.AllArgsConstructor;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class LengthGreaterThanOrEqualsCondition implements StringCondition {
    private final int value;
    public static @NonNull StringCondition compile(@NonNull String value) {
        try { return new LengthGreaterThanOrEqualsCondition(Integer.parseInt(value)); }
        catch (NumberFormatException ignored) { return pers.neige.engine.utils.condition.string.impl.FalseCondition.INSTANCE; }
    }
    @Override public boolean test(@NonNull String input) { return input.length() >= value; }
}
