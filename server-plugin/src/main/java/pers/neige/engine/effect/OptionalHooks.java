package pers.neige.engine.effect;

import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Resolve public methods once per plugin instance without bundling third-party classes. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class OptionalHooks {
    static @NonNull BiFunction<Player, String, LivingEntity> citizens(@NonNull Object plugin) throws ReflectiveOperationException {
        val registry = plugin.getClass().getMethod("getNPCRegistry");
        val lookup = registry.getReturnType().getMethod("getById", int.class);
        val spawned = lookup.getReturnType().getMethod("isSpawned");
        val entity = lookup.getReturnType().getMethod("getEntity");
        return (viewer, id) -> {
            try {
                int number = Integer.parseInt(id);
                if (number < 0 || !Integer.toString(number).equals(id)) return null;
                val npc = lookup.invoke(registry.invoke(plugin), number);
                if (npc == null || !Boolean.TRUE.equals(spawned.invoke(npc))) return null;
                return entity.invoke(npc) instanceof LivingEntity living ? living : null;
            } catch (NumberFormatException invalid) {
                return null;
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Citizens lookup failed", failure);
            }
        };
    }

    static @NonNull BiFunction<Player, String, LivingEntity> mythicNpc(@NonNull Object plugin) throws ReflectiveOperationException {
        val helper = plugin.getClass().getMethod("getAPIHelper");
        val active = helper.getReturnType().getMethod("isMythicMob", UUID.class);
        if (active.getReturnType() != boolean.class) throw new NoSuchMethodException("Expected boolean isMythicMob");
        return (viewer, id) -> {
            try {
                val uuid = UUID.fromString(id);
                if (!uuid.toString().equalsIgnoreCase(id)
                    || !Boolean.TRUE.equals(active.invoke(helper.invoke(plugin), uuid))) return null;
                return Bukkit.getEntity(uuid) instanceof LivingEntity living ? living : null;
            } catch (IllegalArgumentException invalid) {
                return null;
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("MythicMobs lookup failed", failure);
            }
        };
    }

    static @NonNull BiPredicate<Player, String> mythic(@NonNull Object plugin) throws ReflectiveOperationException {
        val helper = plugin.getClass().getMethod("getAPIHelper");
        val cast = helper.getReturnType().getMethod("castSkill", Entity.class, String.class);
        if (cast.getReturnType() != boolean.class) throw new NoSuchMethodException("Expected boolean castSkill");
        return (player, skill) -> {
            try {
                return Boolean.TRUE.equals(cast.invoke(helper.invoke(plugin), player, skill));
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("MythicMobs cast failed", failure);
            }
        };
    }
}
