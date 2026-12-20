package pers.neige.engine.client.action;

import java.util.Map;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.ClientGuiSession;
import org.jetbrains.annotations.Nullable;

/** Nashorn-friendly Promise facade for the server-backed post Future. */
public final class PostPromise {
    @Getter
    private final @NonNull CompletableFuture<Map<String, Object>> future;
    private final @Nullable ClientGuiSession screen;
    private final @Nullable ActionScope scope;

    public PostPromise(@NonNull CompletableFuture<Map<String, Object>> future) {
        this(future, null);
    }

    public PostPromise(@NonNull CompletableFuture<Map<String, Object>> future, @Nullable ClientGuiSession screen) {
        this(future, screen, null);
    }

    PostPromise(@NonNull CompletableFuture<Map<String, Object>> future, @Nullable ClientGuiSession screen,
                @Nullable ActionScope scope) {
        this.future = future;
        this.screen = screen;
        this.scope = scope;
    }

    /** Registers a Nashorn function callback and returns the callback Future for chaining. */
    @NonNull
    public CompletableFuture<Object> then(@Nullable Object handler) {
        return callback(handler);
    }

    /** Non-reserved Java method used by the JavaScript Promise facade. */
    @NonNull
    public CompletableFuture<Object> callback(@Nullable Object handler) {
        return future.thenCompose(output -> {
            if (scope != null && scope.isCancelled()) return CompletableFuture.completedFuture(null);
            if (screen == null) return CompletableFuture.completedFuture(invokeAndRecord(handler, output));
            val result = new CompletableFuture<Object>();
            Runnable callback = () -> {
                try {
                    if (scope != null && scope.isCancelled() || !NeigeEngineMod.isPostActive(screen)) {
                        result.cancel(false);
                    } else result.complete(invokeAndRecord(handler, output));
                } catch (Throwable error) {
                    result.completeExceptionally(error);
                }
            };
            try {
                val minecraft = Minecraft.getInstance();
                if (minecraft.isSameThread()) callback.run();
                else minecraft.execute(callback);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            }
            return result;
        });
    }

    @NonNull
    public CompletableFuture<Map<String, Object>> future() {
        return future;
    }

    private static void recordCallback() {
        try {
            Class<?> mod = Class.forName("pers.neige.engine.client.NeigeEngineMod");
            mod.getMethod("recordPostCallback").invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // The Promise is also unit-tested without the NeoForge runtime.
        }
    }

    @Nullable
    private Object invokeAndRecord(@Nullable Object handler, @Nullable Object output) {
        Object result = screen == null ? invoke(handler, output)
            : screen.evaluatorRuntime().withGlobal("client", new ActionApi(screen, scope), () -> invoke(handler, output));
        recordCallback();
        if (screen != null) screen.recordClientEvent("post-callback");
        return result;
    }

    @Nullable
    private static Object invoke(@Nullable Object handler, @Nullable Object output) {
        if (handler == null) throw new IllegalArgumentException("post.then requires a callback");
        if (handler instanceof Function<?, ?> function) {
            @SuppressWarnings("unchecked")
            Function<Object, Object> callback = (Function<Object, Object>) function;
            return callback.apply(output);
        }
        try {
            Method call = handler.getClass().getMethod("call", Object.class, Object[].class);
            return call.invoke(handler, new Object[]{null, new Object[]{output}});
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error fatal) throw fatal;
            throw new IllegalStateException("Nashorn post callback failed", cause);
        } catch (ReflectiveOperationException error) {
            throw new IllegalArgumentException("post.then requires a Nashorn function", error);
        }
    }
}
