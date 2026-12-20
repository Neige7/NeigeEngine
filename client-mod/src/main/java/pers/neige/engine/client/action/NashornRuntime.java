package pers.neige.engine.client.action;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.script.ScriptEngine;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NashornRuntime {
    private static final @NonNull String API = "pers.neige.neigeitems.libs.nashorn.api.scripting.";

    @NonNull
    static ScriptEngine create() throws Exception {
        val jar = Files.createTempFile("neigeengine-relocated-nashorn-", ".jar");
        jar.toFile().deleteOnExit();
        try (InputStream input = NashornRuntime.class.getResourceAsStream(
            "/neigeengine-runtime/relocated-nashorn-15.4.jar")) {
            if (input == null) throw new IllegalStateException("Missing bundled relocated Nashorn JAR");
            Files.copy(input, jar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        val loader = new URLClassLoader(new URL[]{jar.toUri().toURL()},
            NashornRuntime.class.getClassLoader());
        val factoryClass = Class.forName(API + "NashornScriptEngineFactory", true, loader);
        val factory = factoryClass.getConstructor().newInstance();
        // Use the ClassFilter from the same isolated JAR. Never retry without the policy.
        val filter = Class.forName(API + "ClassFilter", true, loader);
        val denyAll = Proxy.newProxyInstance(loader, new Class<?>[]{filter}, (proxy, method, args) -> switch (method.getName()) {
            case "exposeToScripts" -> false;
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "NeigeEngine client class filter";
            default -> throw new UnsupportedOperationException(method.getName());
        });
        val method = factoryClass.getMethod("getScriptEngine", String[].class, ClassLoader.class, filter);
        val options = new String[]{"--language=es6", "--global-per-engine", "--no-java", "--no-syntax-extensions"};
        val engine = (ScriptEngine) method.invoke(factory, options, loader, denyAll);
        // These Nashorn host functions are separate from Java package lookups.
        engine.eval("""
            (function(root) {
                ["engine", "load", "loadWithNewGlobal", "readLine", "readFully", "quit", "exit"].forEach(function(name) {
                    Object.defineProperty(root, name, {value: void 0, writable: false, configurable: false});
                });
                Object.defineProperty(root, "context", {get: function() {
                    return typeof neigeContext === "undefined" ? void 0 : neigeContext;
                }, configurable: false});
            })(this);
            """);
        return engine;
    }
}
