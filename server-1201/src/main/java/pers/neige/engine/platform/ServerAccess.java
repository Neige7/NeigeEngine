package pers.neige.engine.platform;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import net.minecraft.core.BlockPosition;
import net.minecraft.server.level.PlayerInteractManager;
import org.bukkit.ChatColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.inventory.ItemStack;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.item.ItemComponentView;
import pers.neige.engine.legacy.PluginFrames;

public final class ServerAccess {
    public static final boolean WAIT_FOR_CHANNEL = true;
    private ServerAccess() {}

    public static void send(@NonNull NeigeEnginePlugin plugin, @NonNull Player player, byte @NonNull [] packet) {
        PluginFrames.send(packet, frame -> player.sendPluginMessage(plugin, NeigeEnginePlugin.CHANNEL, frame));
    }

    public static boolean empty(@NonNull ItemStack stack) { return stack.getAmount() <= 0 || stack.getType().isAir(); }

    public static boolean connected(@NonNull Player player) { return player.isOnline() && player.isValid(); }

    public static boolean tracked(@NonNull Entity entity, @NonNull Player player) {
        return entity.getTrackedPlayers().contains(player);
    }

    public static @NonNull Iterable<Player> viewers(@NonNull Chunk chunk) {
        val viewers = new ArrayList<Player>();
        for (val player : chunk.getWorld().getPlayers()) if (sent(player, chunk.getChunkKey())) viewers.add(player);
        return viewers;
    }

    public static @NonNull ItemComponentView item(@NonNull ItemStack stack) {
        val handle = stack instanceof CraftItemStack craft ? craft.handle : CraftItemStack.asNMSCopy(stack);
        return new ItemComponentView(handle == null ? null : handle.v(), handle);
    }

    public static boolean worn(@NonNull ItemStack held, @NonNull ItemStack previous) {
        if (held.getDurability() <= previous.getDurability()) return false;
        val copy = previous.clone();
        copy.setDurability(held.getDurability());
        return held.isSimilar(copy);
    }

    public static @NonNull EntityView entity(@NonNull LivingEntity entity) {
        return new EntityView() {
            @Override public @NonNull String name() { return name(true); }
            @Override public @NonNull String name(boolean ignoreColor) {
                val custom = entity.getCustomName();
                val text = custom == null ? entity.getName() : custom;
                return ignoreColor ? ChatColor.stripColor(text) : text;
            }
            @Override public @NonNull String entityType() { return entity.getType().getKey().toString(); }
            @Override public boolean hostile() { return entity.getSpawnCategory() == SpawnCategory.MONSTER; }
            @Override public @NonNull String category() {
                return switch (entity.getSpawnCategory()) {
                    case ANIMAL -> "creature";
                    case WATER_ANIMAL -> "water_creature";
                    default -> entity.getSpawnCategory().name().toLowerCase(Locale.ROOT);
                };
            }
            @Override public double health() { return entity.getHealth(); }
            @Override public double maxHealth() { return entity.getMaxHealth(); }
        };
    }

    public static boolean sent(@NonNull Player player, long key) {
        val handle = ((CraftPlayer) player).getHandle();
        return handle.chunkLoader != null && handle.x().playerChunkLoader.isChunkSent(handle, (int) key, (int) (key >> 32));
    }

    public static @NonNull Iterable<Chunk> sentChunks(@NonNull Player player) {
        val chunks = new ArrayList<Chunk>();
        val location = player.getLocation();
        val world = player.getWorld();
        int cx = location.getBlockX() >> 4, cz = location.getBlockZ() >> 4;
        int radius = player.getSendViewDistance() + 1;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                if (sent(player, Chunk.getChunkKey(x, z)) && world.isChunkLoaded(x, z)) chunks.add(world.getChunkAt(x, z, false));
            }
        }
        return chunks;
    }

    // Paper 1.20.1 exposes no getter for ServerPlayerGameMode.hasDelayedDestroy.
    private static final class Mining {
        static final @NonNull VarHandle DELAYED;
        static {
            try {
                val type = PlayerInteractManager.class;
                DELAYED = MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVarHandle(type, "j", boolean.class);
            } catch (ReflectiveOperationException missing) {
                throw new ExceptionInInitializerError(missing);
            }
        }
    }

    public static boolean delayed(@NonNull Player player) {
        return (boolean) Mining.DELAYED.get(((CraftPlayer) player).getHandle().e);
    }

    public static boolean canDig(@NonNull Player player, int x, int y, int z, boolean settlement) {
        val handle = ((CraftPlayer) player).getHandle();
        val center = new Location(player.getWorld(), x + .5, y + .5, z + .5);
        return player.getEyeLocation().distanceSquared(center) <= 36
            && handle.x().a(handle, new BlockPosition(x, y, z));
    }
}
