package pers.neige.engine.client.internal;

import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Closing an old handle must never unregister a later use of the same factory. */
public final class Registration implements AutoCloseable {
    private @Nullable Runnable release;

    public Registration(@NonNull Runnable release) {
        this.release = release;
    }

    @Override
    public synchronized void close() {
        if (release == null) return;
        var action = release;
        release = null;
        action.run();
    }
}
