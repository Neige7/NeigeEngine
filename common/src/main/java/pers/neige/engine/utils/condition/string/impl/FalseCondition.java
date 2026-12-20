package pers.neige.engine.utils.condition.string.impl;

import java.util.Collections;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

/** Always-false condition kept for NeigeUtils API compatibility. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FalseCondition implements StringCondition {
    public static final @NonNull FalseCondition INSTANCE = new FalseCondition();
    @Override public boolean test(@NonNull String input) { return false; }
    @Override public @NonNull Set<String> getRequiredFragments() { return Collections.emptySet(); }
}
