package pers.neige.engine.client.action.impl;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionConfig;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.ActionType;

/** Applies a client-only transform to one component without contacting the server. */
@Getter
public final class ComponentTransformAction extends Action {
    private final @NonNull String operation;
    private final @NonNull String component;
    private final @Nullable Object x;
    private final @Nullable Object y;

    public ComponentTransformAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config,
                                    @NonNull String operation) {
        super(manager);
        this.operation = operation;
        this.component = ActionConfig.string(config, "component", ActionConfig.string(config, "id", ""));
        this.x = config.containsKey("x") ? config.get("x")
            : config.getOrDefault("value", config.getOrDefault("degrees", config.get("alpha")));
        this.y = config.get("y");
    }

    @Override public @NonNull ActionType getType() { return ActionType.TRANSFORM; }

    @Override protected @NonNull CompletableFuture<ActionResult> evalAction(@NonNull ActionContext context) {
        if (component.isBlank()) return CompletableFuture.completedFuture(ActionResult.STOP);
        try {
            return CompletableFuture.completedFuture(switch (operation) {
                case "translate", "move", "set-translation" -> {
                    if (y == null) yield ActionResult.STOP;
                    context.client().setTranslation(component, number(x, context), number(y, context));
                    yield ActionResult.SUCCESS;
                }
                case "scale", "set-scale" -> {
                    val value = number(x, context);
                    context.client().setScale(component, value, y == null ? value : number(y, context));
                    yield ActionResult.SUCCESS;
                }
                case "rotate", "set-rotation" -> {
                    context.client().setRotation(component, number(x, context));
                    yield ActionResult.SUCCESS;
                }
                case "alpha", "set-alpha" -> {
                    context.client().setAlpha(component, number(x, context));
                    yield ActionResult.SUCCESS;
                }
                case "reset-transform" -> {
                    context.client().resetTransform(component);
                    yield ActionResult.SUCCESS;
                }
                default -> ActionResult.STOP;
            });
        } catch (NumberFormatException error) {
            return CompletableFuture.completedFuture(ActionResult.STOP);
        }
    }

    @Override public boolean canRunInOtherThread() { return false; }

    private float number(@Nullable Object value, @NonNull ActionContext context) {
        return Float.parseFloat(manager.parseNode(String.valueOf(value == null ? "0" : value), context));
    }
}
