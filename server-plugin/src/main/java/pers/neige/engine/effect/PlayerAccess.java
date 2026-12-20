package pers.neige.engine.effect;

import java.io.IOException;
import java.util.HashMap;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.neigeitems.action.Condition;

/** Compiled on catalog load. Only the player's owning thread may evaluate a rule. */
public record PlayerAccess(@NonNull String parameter, @NonNull String id, @NonNull Predicate<ActionContext> check) {
    @FunctionalInterface
    public interface Compiler {
        @NonNull Predicate<ActionContext> compile(@NonNull String expression);
    }

    public static @NonNull Compiler compiler(@NonNull GuiActionManager manager) {
        return expression -> {
            val condition = new Condition(manager, expression);
            if (condition.getCondition() == null) throw new IllegalArgumentException("条件未编译");
            return condition::easyCheck;
        };
    }

    public static @Nullable PlayerAccess load(@NonNull String parameter, @NonNull String id, @Nullable Object condition,
                                       @Nullable Object permission, @NonNull Compiler compiler) throws IOException {
        val origin = parameter + " " + id;
        if (condition != null && (!(condition instanceof String script) || script.isBlank())) {
            throw new IOException(origin + " 的 condition 应为非空脚本字符串");
        }
        if (permission != null && !(permission instanceof String)) throw new IOException(origin + " 的 permission 应为字符串");
        val legacy = permission == null ? "" : ((String) permission).trim();
        if (permission != null && !(legacy.isEmpty() && (parameter.equals("weaponId") || parameter.equals("mapId")))
            && !legacy.matches(parameter.equals("effectId") ? "[a-zA-Z0-9._-]{1,128}" : "[a-zA-Z0-9._:*-]+")) {
            throw new IOException(origin + " 的旧 permission 不是有效权限节点");
        }
        if (legacy.isEmpty() && condition == null) {
            if (parameter.equals("voiceGroupId")) throw new IOException(origin + " 需要明确指定 condition");
            return null;
        }
        try {
            // Compile separately so a multi-statement condition can never bypass a legacy permission.
            val gate = legacy.isEmpty() ? null : compiler.compile("perm('" + legacy + "')");
            val script = condition == null ? null : compiler.compile((String) condition);
            return new PlayerAccess(parameter, id, gate == null ? script : script == null ? gate : gate.and(script));
        } catch (RuntimeException invalid) {
            throw new IOException(origin + " 的访问条件无法编译");
        }
    }

    public boolean allows(@NonNull Player player, @NonNull GuiActionManager actions) {
        val params = new HashMap<String, Object>();
        params.put(parameter, id);
        params.put("guiManager", actions);
        params.put("effects", actions.getPlugin().getEffects());
        return allows(ActionContext.builder().caster(player).params(params).global(new HashMap<>()).build());
    }

    public boolean allows(@NonNull ActionContext context) {
        try {
            val player = context.getPlayer();
            return player != null && Bukkit.isOwnedByCurrentRegion(player) && player.isOnline() && check.test(context);
        } catch (RuntimeException invalid) {
            return false;
        }
    }
}
