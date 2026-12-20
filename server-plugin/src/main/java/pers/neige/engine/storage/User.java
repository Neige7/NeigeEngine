package pers.neige.engine.storage;

import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime player aggregate owned by the MySQLSaferModified Supplier. */
@Getter
public final class User {
    private final @NonNull Player player;
    private final @NonNull ConcurrentHashMap<String, SlotContainer> containers = new ConcurrentHashMap<>();

    public User(final @NonNull Player player, final @NonNull Map<String, Map<Integer, EngineSlot>> data) {
        this.player = player;
        data.forEach((id, slots) -> containers.put(id, new SlotContainer(this, id, slots)));
    }

    public @NonNull SlotContainer getSlotContainer(final @NonNull String id) {
        validateId(id);
        return containers.computeIfAbsent(id, key -> new SlotContainer(this, key, new HashMap<>()));
    }

    public @NonNull Map<String, Map<Integer, EngineSlot>> exportAllChanges() {
        val result = new HashMap<String, Map<Integer, EngineSlot>>();
        for (val entry : containers.entrySet()) {
            val changes = entry.getValue().exportChanges();
            if (!changes.isEmpty()) result.put(entry.getKey(), changes);
        }
        return result;
    }

    public @NonNull Map<String, SlotContainer> getSlotContainers() {
        return Collections.unmodifiableMap(containers);
    }

    private static void validateId(final @NonNull String id) {
        if (id == null || id.isEmpty() || id.length() > 64 || !id.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Slot container id must match [A-Za-z0-9_-]{1,64}");
        }
    }
}
