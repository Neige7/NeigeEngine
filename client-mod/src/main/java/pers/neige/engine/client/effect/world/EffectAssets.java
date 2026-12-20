package pers.neige.engine.client.effect.world;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Client-thread ownership of cached presets and live instances. The legacy path owns no callbacks. */
@RequiredArgsConstructor
final class EffectAssets<R, A> {
    private final @NonNull Predicate<R> current;
    private final @NonNull Map<String, A> cache = new HashMap<>();
    private final @NonNull IdentityHashMap<A, Lease> owners = new IdentityHashMap<>();
    private final @NonNull ArrayDeque<Lease> pending = new ArrayDeque<>();
    private boolean frameOpen, releasing;

    @RequiredArgsConstructor
    final class Lease {
        private final @NonNull R registration;
        private final @NonNull A asset;
        private final @NonNull Consumer<? super A> release;
        private int references;
        private boolean queued;
        private volatile boolean released;

        boolean retired() { return !current.test(registration); }

        boolean released() { return released; }

        void drop() {
            if (--references == 0 && !queued) {
                queued = true;
                pending.add(this);
            }
        }
    }

    @Nullable A get(@NonNull String id) {
        val asset = cache.get(id);
        if (asset == null || owners.isEmpty()) return asset;
        val owner = owners.get(asset);
        if (owner == null || !owner.retired()) return asset;
        cache.remove(id);
        owner.drop();
        return null;
    }

    void put(@NonNull String id, @NonNull R registration, @NonNull A asset,
             @Nullable Consumer<? super A> release) {
        var owner = owners.get(asset);
        if (owner != null && owner.registration != registration) {
            throw new IllegalArgumentException("Effect asset already belongs to another registration");
        }
        if (release != null) {
            if (owner == null) {
                owner = new Lease(registration, asset, release);
                owners.put(asset, owner);
            }
            owner.references++;
            // A factory may unregister itself or lose its name while loading.
            if (owner.retired()) {
                owner.drop();
                throw new IllegalStateException("Effect factory retired during load");
            }
        }
        val previous = cache.put(id, asset);
        if (previous != null) drop(previous);
    }

    @Nullable Lease retain(@Nullable A asset) {
        val owner = asset == null || owners.isEmpty() ? null : owners.get(asset);
        if (owner != null) owner.references++;
        return owner;
    }

    private void drop(@NonNull A asset) {
        val owner = owners.get(asset);
        if (owner != null) owner.drop();
    }

    void removeIf(@NonNull Predicate<A> discard) {
        cache.values().removeIf(asset -> {
            if (!discard.test(asset)) return false;
            drop(asset);
            return true;
        });
    }

    void retire() {
        if (!owners.isEmpty()) removeIf(asset -> {
            val owner = owners.get(asset);
            return owner != null && owner.retired();
        });
    }

    void clear() {
        if (!owners.isEmpty()) cache.values().forEach(this::drop);
        cache.clear();
    }

    // Custom geometry is deferred. A single fence protects all extracted assets through the
    // frame's final CPU draw, including geometry the renderer elects not to submit.
    void extracting() { frameOpen = !owners.isEmpty(); }

    void afterFrame() {
        frameOpen = false;
        drain();
    }

    void drain() {
        if (frameOpen || releasing || pending.isEmpty()) return;
        releasing = true;
        try {
            for (int count = pending.size(); count > 0; count--) {
                val owner = pending.remove();
                owner.queued = false;
                // A reload may have reacquired the same object before the safe point.
                if (owner.references != 0) continue;
                owner.released = true;
                owners.remove(owner.asset);
                try {
                    owner.release.accept(owner.asset);
                } catch (Throwable error) {
                    Logger.getLogger("NeigeEngine").warning("特效资源释放失败 " + error.getClass().getName());
                }
            }
        } finally {
            releasing = false;
        }
    }
}
