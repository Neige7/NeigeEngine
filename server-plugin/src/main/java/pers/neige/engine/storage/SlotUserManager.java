package pers.neige.engine.storage;

import com.germmc.mysqlsafermodified.manager.SupplierManager;
import com.germmc.mysqlsafermodified.supplier.Supplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.NeigeEnginePlugin;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** MySQLSaferModified Supplier and in-memory User index for NeigeEngine. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SlotUserManager extends ConcurrentHashMap<UUID, User> implements Supplier {
    public static final @NonNull SlotUserManager INSTANCE = new SlotUserManager();

    public void register() {
        SupplierManager.registerSupplier(this);
    }

    public void unregister() {
        SupplierManager.deleteSupplier(this);
    }

    @NonNull
    public User getOrCreate(final @NonNull Player player,
                            final @NonNull Map<String, Map<Integer, EngineSlot>> data) {
        return computeIfAbsent(player.getUniqueId(), key -> new User(player, data));
    }

    @Override
    @NonNull
    public String getName() {
        return NeigeEnginePlugin.class.getName();
    }

    @Override
    public void loadData(final @NonNull Player player) {
        SlotStorage.INSTANCE.loadUser(player);
    }

    @Override
    public void cycleSaveData(final @NonNull Collection<Player> players) {
        SlotStorage.INSTANCE.saveUsers(players);
    }

    @Override
    public void saveData(final @NonNull Player player) {
        val uuid = player.getUniqueId();
        val user = get(uuid);
        if (user == null) return;
        try {
            SlotStorage.INSTANCE.saveUser(user);
        } finally {
            remove(uuid);
        }
    }
}
