package pers.neige.engine.user;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

/** Mutable server-side state for one component in one GUI instance. */
@Getter
@RequiredArgsConstructor
public final class GuiComponentInstance {
    private final @NonNull String id;
    private final @NonNull String type;
    private final @NonNull String parent;
    @Setter
    private boolean visible = true;
    @Setter
    private @Nullable Object value;
    private long refreshCount;

    public void markRefreshed() {
        refreshCount++;
    }
}
