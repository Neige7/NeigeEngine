package pers.neige.engine.common.network;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;

/** Bounded server-authored visual weapon phase sent independently to each observer. */
public record WeaponActionCommand(@NonNull UUID target, long sequence, @NonNull String phase,
                                  @NonNull String hand, @NonNull String item, @Nullable UUID projectile) {
    public WeaponActionCommand(UUID target, long sequence, String phase, String hand, String item) {
        this(target, sequence, phase, hand, item, null);
    }

    public WeaponActionCommand {
        if (sequence <= 0 || !phase(phase) || !hand(hand) || !item(item)
            || projectile != null && !"release".equals(phase)) {
            throw new IllegalArgumentException("Invalid weapon action");
        }
    }

    public static @Nullable WeaponActionCommand parse(@NonNull NbtCompound data) {
        try {
            if (data.get("sequence") == null || data.get("sequence").type() != NbtTag.Type.LONG) return null;
            val target = uuid(data.getString("target", ""));
            val projectile = data.contains("projectile") ? uuid(data.getString("projectile", "")) : null;
            val sequence = data.getLong("sequence", 0);
            val phase = data.getString("phase", "");
            val hand = data.getString("hand", "");
            val item = data.getString("item", "");
            return new WeaponActionCommand(target, sequence, phase, hand, item, projectile);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public @NonNull NbtCompound writeTo(@NonNull NbtCompound data) {
        if (projectile != null) data.putString("projectile", projectile.toString());
        else data.remove("projectile");
        return data.putString("target", target.toString()).putLong("sequence", sequence)
            .putString("phase", phase).putString("hand", hand).putString("item", item);
    }

    private static UUID uuid(String value) {
        if (value.length() != 36) throw new IllegalArgumentException("Invalid UUID");
        val uuid = UUID.fromString(value);
        if (!uuid.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException("Invalid UUID");
        return uuid;
    }

    private static boolean phase(String value) {
        return "charge".equals(value) || "release".equals(value) || "cancel".equals(value);
    }

    private static boolean hand(String value) {
        return "main".equals(value) || "off".equals(value);
    }

    private static boolean item(String value) {
        if (value.isEmpty() || value.length() > 128) return false;
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1 || colon != value.lastIndexOf(':')) return false;
        return value.lastIndexOf('/', colon) < 0 && value.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= '0' && c <= '9'
            || c == ':' || c == '_' || c == '.' || c == '-' || c == '/');
    }
}
