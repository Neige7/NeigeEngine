package pers.neige.engine.data;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.Condition;

/** One post endpoint owned by one GUI definition. */
@Getter
@RequiredArgsConstructor
public final class GuiPostHandler {
    private final @NonNull String channel;
    @Nullable
    private final Condition condition;
    private final @NonNull Action actions;
    private final @NonNull Action deny;
}
