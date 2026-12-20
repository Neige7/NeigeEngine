package pers.neige.engine.manager;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.action.ActionContext;

/** Keep the optional PlaceholderAPI types out of the engine's boot path. */
@RequiredArgsConstructor
final class PapiVariable extends PlaceholderExpansion {
    private final @NonNull ServerVariables variables;
    private final @NonNull ServerVariables.Key key;
    private final @NonNull String author;
    private final @NonNull String version;

    static @NonNull Runnable install(@NonNull ServerVariables variables, @NonNull ServerVariables.Key key,
                                     @NonNull ServerVariables.Definition initial) {
        val owner = new PapiVariable(variables, key, initial.author(), initial.version());
        val registry = PlaceholderAPIPlugin.getInstance().getLocalExpansionManager();
        if (registry.getExpansion(key.id()) != null || !owner.register()) {
            throw new IllegalArgumentException("PAPI 标识无法注册 " + key.id());
        }
        return () -> {
            if (registry.getExpansion(key.id()) == owner) owner.unregister();
        };
    }

    @Override public @NonNull String getIdentifier() { return key.id(); }

    @Override public @NonNull String getAuthor() {
        val definition = variables.definition(key);
        return definition == null ? author : definition.author();
    }

    @Override public @NonNull String getVersion() {
        val definition = variables.definition(key);
        return definition == null ? version : definition.version();
    }

    @Override public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(@Nullable OfflinePlayer player, @NonNull String params) {
        // A placeholder can be queried from an unrelated thread. Do not expose a live player there.
        val caster = player instanceof Player online && !Bukkit.isOwnedByCurrentRegion(online) ? null : player;
        return variables.evaluate(key, new ActionContext(caster), params);
    }
}
