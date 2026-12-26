package pers.neige.engine.client.effect.world;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;

/** A model payload can precede the add-entity packet. Do not load an asset until the entity exists. */
final class PendingEntityModels {
    static final int LIMIT = 64;
    static final int LIFETIME = 40;
    private final Map<UUID, Request> queued = new LinkedHashMap<>();
    private record Request(Object level, String model, long deadline) {}
    private long ticks;

    boolean waitFor(@NonNull Object level, @NonNull UUID target, @NonNull String model) {
        if (queued.size() >= LIMIT && !queued.containsKey(target)) return false;
        queued.put(target, new Request(level, model, ticks + LIFETIME));
        return true;
    }

    void cancel(@NonNull UUID target) { queued.remove(target); }
    void clear() { queued.clear(); }
    int size() { return queued.size(); }

    void tick(Object level, @NonNull Predicate<UUID> present, @NonNull BiConsumer<UUID, String> attach) {
        ticks++;
        if (queued.isEmpty()) return;
        // Resolving a model may invoke a factory. No callback runs inside a live map iterator.
        for (val entry : Map.copyOf(queued).entrySet()) {
            val id = entry.getKey();
            val request = entry.getValue();
            if (request.level != level || ticks > request.deadline) {
                queued.remove(id, request);
            } else if (present.test(id) && queued.remove(id, request)) {
                attach.accept(id, request.model);
            }
        }
    }
}
