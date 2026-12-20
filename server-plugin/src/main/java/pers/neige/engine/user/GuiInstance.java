package pers.neige.engine.user;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.gui.GuiInputData;
import pers.neige.engine.data.GuiDefinition;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.ActionContext;
import org.bukkit.entity.Player;

/** Runtime state shared by normal GUI, HUD and world GUI instances. */
@Getter
public abstract class GuiInstance {
    public final @NonNull UUID playerId;
    public final @NonNull String sessionId;
    public final @NonNull Player player;
    public final @NonNull GuiDefinition definition;
    public final @NonNull String type;
    public final long createdAt;
    public final @NonNull Map<String, String> variables;
    public final @NonNull GuiVariableBatch variableBatch;
    public final @NonNull Map<String, Object> global = new ConcurrentHashMap<>();
    public final @NonNull Map<String, GuiComponentInstance> components = new ConcurrentHashMap<>();
    @Getter(AccessLevel.NONE)
    private volatile boolean active = true;
    @Setter
    private volatile long closedAt;

    protected GuiInstance(@NonNull String sessionId, @NonNull String type, @NonNull Player player,
                          @NonNull GuiDefinition definition) {
        this.playerId = player.getUniqueId();
        this.sessionId = sessionId;
        this.type = type;
        this.player = player;
        this.definition = definition;
        this.createdAt = System.currentTimeMillis();
        this.variables = new ConcurrentHashMap<>(definition.variables);
        // Client updates also refresh input sources, section caches and mapped inventories.
        boolean variablesOnly = definition.sections.isEmpty() && "frame".equals(definition.refresh.mode());
        for (val component : definition.components.values()) {
            components.put(component.id, new GuiComponentInstance(component.id, component.type, component.parent));
            if (variablesOnly && (GuiInputData.isInput(component.type)
                || "slot".equalsIgnoreCase(component.type) && !String.valueOf(component.identifier).isBlank()
                || component.refresh != null && !"frame".equals(component.refresh.mode()))) variablesOnly = false;
        }
        this.variableBatch = new GuiVariableBatch(variables, variablesOnly ? Map.copyOf(variables) : null);
    }

    @NonNull
    public String guiId() {
        return definition.id;
    }

    public boolean matchesSession(@Nullable String value) {
        return value == null || value.isBlank() || value.equals(sessionId);
    }

    public boolean isActive() {
        return active;
    }

    @Nullable
    public GuiComponentInstance component(@Nullable String componentId) {
        return componentId == null ? null : components.get(componentId);
    }

    public void markComponentRefreshed(@Nullable String componentId) {
        val component = component(componentId);
        if (component != null) component.markRefreshed();
    }

    public void close() {
        active = false;
        variableBatch.discard();
        closedAt = System.currentTimeMillis();
    }

    @NonNull
    public ActionContext actionContext(@NonNull GuiActionManager actions, @Nullable Map<String, Object> values) {
        val params = new LinkedHashMap<String, Object>();
        if (values != null) params.putAll(values);
        params.putIfAbsent("gui", guiId());
        params.putIfAbsent("gui-instance", this);
        params.putIfAbsent("guiManager", actions);
        return ActionContext.builder().caster(player).global(global).params(params).build();
    }
}
