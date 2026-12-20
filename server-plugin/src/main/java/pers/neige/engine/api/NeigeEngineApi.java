package pers.neige.engine.api;

import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.effect.block.CustomBlockManager;
import pers.neige.engine.platform.ServerAccess;
import pers.neige.engine.region.RegionManager;
import pers.neige.engine.schedule.ScheduleManager;

/** Obtain from NeigeEnginePlugin.getInstance().getApi() after enable. Catalog methods return snapshots. */
@RequiredArgsConstructor
public final class NeigeEngineApi {
    private final @NonNull NeigeEnginePlugin plugin;

    private @NonNull NeigeEnginePlugin engine() {
        if (!plugin.isEnabled() || plugin.getGuiManager() == null || plugin.getCustomBlocks() == null) {
            throw new IllegalStateException("NeigeEngine is not enabled");
        }
        return plugin;
    }

    public @NonNull EnginePlayer player(@NonNull Player player) { return new EnginePlayer(engine(), player); }

    public @NonNull List<String> guiIds() { return List.copyOf(engine().guiManager().ids()); }
    public @NonNull Map<String, String> presetTypes() { return engine().getEffects().presetTypes(); }
    public @NonNull Set<String> keyIds() { return engine().getEffects().keyIds(); }
    public @NonNull Set<String> itemModelIds() { return engine().getEffects().itemModelIds(); }
    public @NonNull Set<String> navigationIds() { return engine().getEffects().navigationIds(); }
    public @NonNull RegionManager regions() { return engine().getRegions(); }
    public @NonNull ScheduleManager schedulers() { return engine().getSchedulers(); }
    public @NonNull CustomBlockManager blocks() { return engine().getCustomBlocks(); }

    public @NonNull Set<String> itemConditionIds() {
        return Set.copyOf(engine().guiManager().itemConditions().getConditions().keySet());
    }

    public @NonNull Set<String> entityConditionIds() {
        return engine().guiManager().entityConditions().named().keySet();
    }

    public boolean matchesItem(@NonNull String rule, @Nullable ItemStack item) {
        return item != null && engine().guiManager().itemConditions().matches(rule, item);
    }

    /** Use the same type, category, name and health fields as the client. Reads only on the entity's owner. */
    public boolean matchesEntity(@NonNull String id, @NonNull LivingEntity entity) {
        if (!Bukkit.isOwnedByCurrentRegion(entity)) throw new IllegalStateException("Expected entity owner thread");
        return matchesEntity(id, ServerAccess.entity(entity));
    }

    public boolean matchesEntity(@NonNull String id, @NonNull EntityView entity) {
        val condition = engine().guiManager().entityConditions().named().get(id);
        return condition != null && condition.matches(entity);
    }
}
