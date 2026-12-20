package pers.neige.engine.utils.condition.string.impl;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

/** Always-true condition kept for NeigeUtils API compatibility. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TrueCondition implements StringCondition {
    public static final @NonNull TrueCondition INSTANCE = new TrueCondition();
    @Override public boolean test(@NonNull String input) { return true; }
}
