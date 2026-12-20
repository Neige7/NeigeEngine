package pers.neige.engine.client.gui;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** A GUI name can be shared by several instances. Only the originating instance owns a reply. */
@RequiredArgsConstructor
public final class PendingPosts {
    private record Request(@NonNull ClientGuiSession owner, @NonNull CompletableFuture<Map<String, Object>> future) {}

    private final @NonNull Predicate<ClientGuiSession> current;
    private final @NonNull Map<String, Request> requests = new ConcurrentHashMap<>();

    public @NonNull CompletableFuture<Map<String, Object>> start(@NonNull String id, @NonNull ClientGuiSession owner) {
        val future = new CompletableFuture<Map<String, Object>>();
        val request = new Request(owner, future);
        requests.put(id, request);
        future.orTimeout(30, TimeUnit.SECONDS).whenComplete((value, error) -> requests.remove(id, request));
        if (!current.test(owner)) future.cancel(false);
        return future;
    }

    public @Nullable CompletableFuture<Map<String, Object>> take(@NonNull String id) {
        val request = requests.remove(id);
        if (request == null) return null;
        if (current.test(request.owner)) return request.future;
        request.future.cancel(false);
        return null;
    }

    public void cancel(@Nullable ClientGuiSession owner) {
        if (requests.isEmpty()) return;
        requests.forEach((id, request) -> {
            if ((owner == null || owner == request.owner) && requests.remove(id, request)) request.future.cancel(false);
        });
    }

    public boolean contains(@NonNull String id) { return requests.containsKey(id); }
    public int size() { return requests.size(); }
}
