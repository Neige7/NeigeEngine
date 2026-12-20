package pers.neige.engine.utils.condition.string;

import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Precompiled predicate. Search fragments are optional hints for the server's batch index. */
public interface StringCondition {
    boolean test(@NonNull String input);

    default boolean test(@NonNull String input, @NonNull Object ignored) {
        return test(input);
    }

    default boolean test(@NonNull String input, @NonNull Object ignored, @NonNull Map<String, ?> ignoredEmits) {
        return test(input);
    }

    /** Compatibility overload retained for callers that already prepared emit results. */
    default boolean test(@NonNull String input, @NonNull Map<String, ?> ignoredEmits) {
        return test(input);
    }

    default void loadFragments(@NonNull Set<String> fragments) {
    }

    default @Nullable Set<String> getRequiredFragments() {
        return null;
    }
}
