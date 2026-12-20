package pers.neige.engine.utils.condition.string.impl.leaf;

import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class GreaterThanCondition implements StringCondition {
    private final double value;
    public static @NonNull StringCondition compile(@NonNull String value) { return numeric(value, 0); }
    @Override public boolean test(@NonNull String input) { return number(input) > value; }
    static double number(@NonNull String input) { try { return Double.parseDouble(input); } catch (NumberFormatException ignored) { return Double.NaN; } }
    static @NonNull StringCondition numeric(@NonNull String text, int operator) {
        try { val value = Double.parseDouble(text); return input -> {
            double actual = number(input); if (Double.isNaN(actual)) return false;
            return operator == 0 ? actual > value : operator == 1 ? actual >= value
                : operator == 2 ? actual < value : actual <= value;
        }; } catch (NumberFormatException ignored) { return pers.neige.engine.utils.condition.string.impl.FalseCondition.INSTANCE; }
    }
}
