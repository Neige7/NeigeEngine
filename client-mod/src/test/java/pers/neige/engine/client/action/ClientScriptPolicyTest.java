package pers.neige.engine.client.action;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import javax.script.ScriptException;
import javax.script.SimpleBindings;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.ClientGuiSession;
import static org.junit.jupiter.api.Assertions.*;

class ClientScriptPolicyTest {
    @Test
    void rejectsClassImportsAndOmitsHostGlobals() throws Exception {
        val runtime = new ScriptRuntime();
        val bindings = new SimpleBindings();
        assertThrows(ScriptException.class, () -> runtime.eval("Java.type('java.lang.String')", bindings));
        assertThrows(ScriptException.class, () -> runtime.eval("Packages.java.lang.Integer", bindings));
        for (val name : new String[]{"engine", "context", "Java", "Packages", "JavaImporter", "java", "javax",
                "load", "loadWithNewGlobal", "readLine", "readFully", "quit", "exit"}) {
            assertEquals("undefined", runtime.eval("typeof " + name, bindings), name);
        }
        assertEquals(true, runtime.eval("Math.round(4.1) === 4", bindings));
    }

    @Test
    void normalClientLibraryAndBindingsStillWork() throws Exception {
        val values = new HashMap<String, String>();
        val screen = (ClientGuiSession) Proxy.newProxyInstance(ClientGuiSession.class.getClassLoader(),
            new Class<?>[]{ClientGuiSession.class}, (proxy, method, args) -> switch (method.getName()) {
                case "setClientVariable" -> values.put((String) args[0], (String) args[1]);
                case "resolveClientValue" -> values.get(args[0]);
                default -> throw new UnsupportedOperationException(method.getName());
            });
        val bindings = new ClientScriptContext("test", "button", "click", "ready",
            Map.of("prefix", "test"), Map.of("output", "ok"), new ActionApi(screen, null)).bindings(null);
        val runtime = new ScriptRuntime();
        assertEquals(true, runtime.eval("""
            context.componentId === component && context.getActionId() === action &&
            context.value === value && context.global.output === output &&
            typeof client.getScreen === "undefined" && typeof client.getScope === "undefined" &&
            typeof context.getScreen === "undefined" && typeof context.getScope === "undefined"
            """, bindings));
        assertEquals(true, runtime.eval("""
            (function() {
                const text = String(variables.prefix) + '-' + value;
                return neigeClientSetVariable(client, 'status', text) && client.getVariable('status') === text;
            })()
            """, bindings));
        assertEquals("test-ready", values.get("status"));
        val evaluator = new ClientScriptContext("test", "label", "render", "", Map.of(), Map.of(), null).bindings(null);
        assertEquals("label", runtime.eval("context.componentId", evaluator));
        assertEquals("undefined", runtime.eval("typeof context", new SimpleBindings()));
    }
}
