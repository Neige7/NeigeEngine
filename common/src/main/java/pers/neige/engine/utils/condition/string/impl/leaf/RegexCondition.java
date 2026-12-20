package pers.neige.engine.utils.condition.string.impl.leaf;

import java.util.regex.Pattern;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class RegexCondition implements StringCondition {
    private final @NonNull Pattern pattern;
    public static @NonNull StringCondition compile(@NonNull String value) {
        try { return new RegexCondition(Pattern.compile(value)); }
        catch (RuntimeException ignored) { return pers.neige.engine.utils.condition.string.impl.FalseCondition.INSTANCE; }
    }
    @Override public boolean test(@NonNull String input) { return pattern.matcher(input).find(); }
}
