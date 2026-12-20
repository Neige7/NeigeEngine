package pers.neige.engine.utils.condition.string.impl.leaf;

import java.util.Collections;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import pers.neige.engine.utils.condition.string.StringCondition;

@AllArgsConstructor
public final class StartsWithCondition implements StringCondition {
    private final @NonNull String args;
    @Override public boolean test(@NonNull String input) { return input.startsWith(args); }
    @Override public void loadFragments(@NonNull Set<String> values) { values.add(args); }
    @Override public @NonNull Set<String> getRequiredFragments() { return Collections.singleton(args); }
}
