package pers.neige.engine.client.action;

import java.util.Map;
import javax.script.Bindings;
import javax.script.SimpleBindings;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.node.impl.PlayerParser;

/** Values exposed to scripts. Never retain the GUI, its engine or the native event scope here. */
@Getter
@RequiredArgsConstructor
public final class ClientScriptContext {
    private final @NonNull String gui;
    private final @NonNull String componentId;
    private final @NonNull String actionId;
    private final @NonNull String value;
    private final @NonNull Map<String, Object> variables;
    private final @NonNull Map<String, Object> global;
    private final @Nullable ActionApi client;

    public @NonNull Bindings bindings(@Nullable PlayerParser.View player) {
        val bindings = new SimpleBindings();
        bindings.putAll(variables);
        bindings.put("variables", variables);
        bindings.put("vars", variables);
        bindings.put("global", global);
        bindings.put("glo", global);
        if (client != null) {
            bindings.put("input", global.get("input"));
            bindings.put("output", global.get("output"));
            bindings.put("client", client);
        }
        bindings.put("gui", gui);
        bindings.put("component", componentId);
        bindings.put("action", actionId);
        bindings.put("value", value);
        bindings.put("neigeContext", this);
        bindings.put("player", player);
        bindings.put("target", player);
        return bindings;
    }
}
