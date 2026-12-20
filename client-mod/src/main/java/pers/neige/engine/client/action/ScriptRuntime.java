package pers.neige.engine.client.action;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.script.Bindings;
import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Shared Nashorn runtime for client actions, Evaluators, and node conditions. */
@Getter
public final class ScriptRuntime {
    private final @NonNull ScriptEngine engine;
    private final @NonNull Compilable compilable;
    @Getter(AccessLevel.NONE)
    private final @NonNull ThreadLocal<AtomicReference<Exception>> compilationFailure = new ThreadLocal<>();

    public ScriptRuntime() throws Exception {
        engine = NashornRuntime.create();
        if (!(engine instanceof Compilable value)) {
            throw new IllegalStateException("The bundled Nashorn engine is not compilable");
        }
        compilable = value;
        loadJSLib();
    }

    @NonNull
    public CompiledScript compile(@NonNull String source) throws Exception {
        try { return compilable.compile(source); }
        catch (Exception error) {
            val current = compilationFailure.get();
            if (current != null) current.set(error);
            throw error;
        }
    }

    /** Reject a whole action tree even when a nested action or evaluator handles its own syntax error. */
    @NonNull
    public <T> T requireValidScripts(@NonNull Supplier<T> compiler) {
        val failure = new AtomicReference<Exception>();
        val outer = compilationFailure.get();
        compilationFailure.set(failure);
        try {
            val result = compiler.get();
            if (failure.get() != null) throw new IllegalArgumentException("Invalid client script", failure.get());
            return result;
        } finally {
            if (outer == null) compilationFailure.remove();
            else compilationFailure.set(outer);
        }
    }

    @Nullable
    public Object eval(@NonNull String source, @NonNull Bindings bindings) throws Exception {
        return compile(source).eval(bindings);
    }

    /** Updates a global visible to delayed Nashorn callbacks. */
    public void putGlobal(@NonNull String key, @Nullable Object value) {
        engine.put(key, value);
    }

    /** A Nashorn engine global shadows the bindings of every subsequent action. */
    public @Nullable Object withGlobal(@NonNull String key, @NonNull Object value, @NonNull Supplier<?> callback) {
        val globals = engine.getBindings(ScriptContext.ENGINE_SCOPE);
        boolean present = globals.containsKey(key);
        val previous = globals.put(key, value);
        try {
            return callback.get();
        } finally {
            if (present) globals.put(key, previous);
            else globals.remove(key);
        }
    }

    private void loadJSLib() throws Exception {
        try (InputStream input = ScriptRuntime.class.getResourceAsStream(
            "/ClientJavaScriptLib/lib.js")) {
            if (input == null) throw new IllegalStateException("Missing client JavaScript library");
            try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                engine.eval(reader);
            }
        }
    }
}
