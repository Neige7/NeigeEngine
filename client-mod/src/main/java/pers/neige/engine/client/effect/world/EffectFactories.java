package pers.neige.engine.client.effect.world;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.EffectAsset;

final class EffectFactories {
    // Keep identity equality: removal must never compare a mod's factory or callback under the map lock.
    @Getter
    @Accessors(fluent = true)
    @RequiredArgsConstructor
    static final class Registration {
        private final @NonNull String type;
        private final @NonNull EffectAsset.Factory factory;
        private final @Nullable Consumer<? super EffectAsset> onRelease;
    }

    private static final @NonNull Set<String> RESERVED = Set.of(
        "camera", "sound", "trail", "shockwave", "gif", "screen", "environment",
        "camera-impact", "animation-hold", "entity-glow");
    private final @NonNull Map<String, Registration> types = new ConcurrentHashMap<>();
    private final @NonNull AtomicBoolean retired = new AtomicBoolean();

    EffectFactories(@NonNull EffectAsset.Factory model, @NonNull EffectAsset.Factory particle,
                    @NonNull EffectAsset.Factory sprite) {
        register("model", model);
        register("particle", particle);
        register("sprite", sprite);
    }

    void register(@NonNull String type, @NonNull EffectAsset.Factory factory) {
        add(new Registration(type, factory, null));
    }

    @NonNull Runnable register(@NonNull String type, @NonNull EffectAsset.Factory factory,
                               @NonNull Consumer<? super EffectAsset> onRelease) {
        val entry = new Registration(type, factory, onRelease);
        add(entry);
        return () -> {
            if (types.remove(type, entry)) retired.set(true);
        };
    }

    private void add(@NonNull Registration entry) {
        val type = entry.type;
        if (type.isBlank() || RESERVED.contains(type) || types.putIfAbsent(type, entry) != null) {
            throw new IllegalArgumentException("Duplicate or reserved effect type " + type);
        }
    }

    @Nullable Registration get(@NonNull String type) {
        return types.get(type);
    }

    boolean isCurrent(@NonNull Registration entry) {
        return types.get(entry.type) == entry;
    }

    // Coalesce arbitrary-thread removals into one client-side sweep, without retaining retired factories.
    boolean takeRetired() {
        return retired.get() && retired.getAndSet(false);
    }
}
