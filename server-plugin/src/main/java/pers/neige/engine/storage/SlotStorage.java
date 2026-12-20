package pers.neige.engine.storage;

import com.germmc.mysqlsafermodified.storage.implementation.StorageImplementation;
import com.germmc.mysqlsafermodified.utils.UUIDUtils;
import pers.neige.engine.NeigeEnginePlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import pers.neige.neigeitems.annotation.Awake;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** SQL implementation for the engine's per-player named slot containers. */
public final class SlotStorage extends StorageImplementation {
    @Nullable
    public static SlotStorage INSTANCE;

    private final @NonNull String selectSlots = statementProcessor.apply(
        "SELECT `container`, `slot`, `item`, `amount` FROM `{prefix}_slot` WHERE `uuid` = ?"
    );
    private final @NonNull String upsertItem = statementProcessor.apply(
        "INSERT INTO `{prefix}_slot` (`uuid`, `container`, `slot`, `item`, `amount`) VALUES (?, ?, ?, ?, ?) "
            + "ON DUPLICATE KEY UPDATE `item` = VALUES(`item`), `amount` = VALUES(`amount`)"
    );
    private final @NonNull String upsertAmount = statementProcessor.apply(
        "INSERT INTO `{prefix}_slot` (`uuid`, `container`, `slot`, `amount`) VALUES (?, ?, ?, ?) "
            + "ON DUPLICATE KEY UPDATE `amount` = VALUES(`amount`)"
    );
    private final @NonNull String deleteSlot = statementProcessor.apply(
        "DELETE FROM `{prefix}_slot` WHERE `uuid` = ? AND `container` = ? AND `slot` = ?"
    );

    private SlotStorage() {
        super(NeigeEnginePlugin.getInstance(), NeigeEnginePlugin.getTablePrefix());
    }

    public static void initInstance() {
        INSTANCE = new SlotStorage();
    }

    @NonNull
    public User loadUser(final @NonNull Player player) {
        val uuid = player.getUniqueId();
        val cached = SlotUserManager.INSTANCE.get(uuid);
        if (cached != null) return cached;
        try (Connection connection = getConnectionFactory().getConnection()) {
            return SlotUserManager.INSTANCE.getOrCreate(player, selectSlots(connection, uuid));
        } catch (SQLException error) {
            throw new RuntimeException("Unable to load NeigeEngine slot data", error);
        }
    }

    public void saveUsers(final @NonNull Collection<?> users) {
        if (users.isEmpty()) return;
        try (Connection connection = getConnectionFactory().getConnection()) {
                for (val value : users) {
                    final @Nullable User user;
                if (value instanceof User) user = (User) value;
                else if (value instanceof Player) user = SlotUserManager.INSTANCE.get(((Player) value).getUniqueId());
                else continue;
                if (user != null) saveUser(user, connection);
            }
        } catch (SQLException error) {
            throw new RuntimeException("Unable to save NeigeEngine slot data", error);
        }
    }

    public void saveUser(final @NonNull User user) {
        try (Connection connection = getConnectionFactory().getConnection()) {
            saveUser(user, connection);
        } catch (SQLException error) {
            throw new RuntimeException("Unable to save NeigeEngine slot data", error);
        }
    }

    private void saveUser(final @NonNull User user, final @NonNull Connection connection) throws SQLException {
        val changes = user.exportAllChanges();
        if (changes.isEmpty()) return;
        try (
            java.sql.PreparedStatement delete = connection.prepareStatement(deleteSlot);
            java.sql.PreparedStatement item = connection.prepareStatement(upsertItem);
            java.sql.PreparedStatement amount = connection.prepareStatement(upsertAmount)
        ) {
            val uuid = UUIDUtils.bytesFromUuid(user.getPlayer().getUniqueId());
            for (Map.Entry<String, Map<Integer, EngineSlot>> container : changes.entrySet()) {
                for (Map.Entry<Integer, EngineSlot> entry : container.getValue().entrySet()) {
                    val slot = entry.getValue();
                    if (slot == null) {
                        delete.setBytes(1, uuid);
                        delete.setString(2, container.getKey());
                        delete.setInt(3, entry.getKey());
                        delete.addBatch();
                    } else if (slot.isNeedSaveItemStack()) {
                        item.setBytes(1, uuid);
                        item.setString(2, container.getKey());
                        item.setInt(3, entry.getKey());
                        item.setBytes(4, slot.getItemStack().serializeAsBytes());
                        item.setInt(5, slot.getAmount());
                        item.addBatch();
                    } else {
                        amount.setBytes(1, uuid);
                        amount.setString(2, container.getKey());
                        amount.setInt(3, entry.getKey());
                        amount.setInt(4, slot.getAmount());
                        amount.addBatch();
                    }
                }
            }
            delete.executeBatch();
            item.executeBatch();
            amount.executeBatch();
        }
    }

    @NonNull
    private Map<String, Map<Integer, EngineSlot>> selectSlots(final @NonNull Connection connection,
                                                               final @NonNull UUID uuid)
        throws SQLException {
        val result = new ConcurrentHashMap<String, Map<Integer, EngineSlot>>();
        try (java.sql.PreparedStatement statement = connection.prepareStatement(selectSlots)) {
            statement.setBytes(1, UUIDUtils.bytesFromUuid(uuid));
            try (java.sql.ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    final @Nullable byte[] bytes = rows.getBytes("item");
                    val amount = rows.getInt("amount");
                    if (bytes == null || bytes.length == 0 || amount <= 0) continue;
                    try {
                        val item = org.bukkit.inventory.ItemStack.deserializeBytes(bytes);
                        val container = rows.getString("container");
                        val slot = rows.getInt("slot");
                        if (container == null || container.isBlank()) continue;
                        result.computeIfAbsent(container, key -> new ConcurrentSkipListMap<>())
                            .put(slot, new EngineSlot(item, amount));
                    } catch (RuntimeException ignored) {
                        NeigeEnginePlugin.getInstance().getLogger().warning(
                            "跳过一个无法读取的 NeigeEngine 槽位记录"
                        );
                    }
                }
            }
        }
        return result;
    }
}
