package pers.neige.engine.platform;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobCategory;
import org.bukkit.Chunk;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.item.ComponentText;
import pers.neige.engine.item.ItemComponentView;

public final class ServerAccess {
    public static final boolean WAIT_FOR_CHANNEL = false;
    private ServerAccess() {}

    public static void send(@NonNull NeigeEnginePlugin plugin, @NonNull Player player, byte @NonNull [] packet) {
        player.sendPluginMessage(plugin, NeigeEnginePlugin.CHANNEL, packet);
    }

    public static boolean empty(@NonNull ItemStack stack) { return stack.isEmpty(); }

    public static boolean connected(@NonNull Player player) { return player.isConnected(); }

    public static boolean tracked(@NonNull Entity entity, @NonNull Player player) {
        return entity.getTrackedBy().contains(player);
    }

    public static @NonNull Iterable<Player> viewers(@NonNull Chunk chunk) { return chunk.getPlayersSeeingChunk(); }

    public static boolean worn(@NonNull ItemStack held, @NonNull ItemStack previous) {
        return held.getDataOrDefault(DataComponentTypes.DAMAGE, 0) > previous.getDataOrDefault(DataComponentTypes.DAMAGE, 0)
            && held.matchesWithoutData(previous, Set.of(DataComponentTypes.DAMAGE), true);
    }

    public static boolean sent(@NonNull Player player, long key) { return player.isChunkSent(key); }

    public static @NonNull Iterable<Chunk> sentChunks(@NonNull Player player) { return player.getSentChunks(); }

    public static @NonNull ItemComponentView item(@NonNull ItemStack stack) {
        return new ItemComponentView(CraftItemStack.unwrap(stack), CraftRegistry::getMinecraftRegistry);
    }

    public static @NonNull EntityView entity(@NonNull LivingEntity entity) {
        val handle = ((CraftLivingEntity) entity).getHandle();
        return new EntityView() {
            @Override public @NonNull String name() { return name(true); }
            @Override public @NonNull String name(boolean ignoreColor) {
                val text = ComponentText.render(handle.getName(), ignoreColor);
                return ignoreColor && text.indexOf('§') >= 0 ? ChatFormatting.stripFormatting(text) : text;
            }
            @Override public @NonNull String entityType() { return entity.getType().getKey().toString(); }
            @Override public boolean hostile() { return handle.getType().getCategory() == MobCategory.MONSTER; }
            @Override public @NonNull String category() { return handle.getType().getCategory().getSerializedName(); }
            @Override public double health() { return handle.getHealth(); }
            @Override public double maxHealth() { return handle.getMaxHealth(); }
        };
    }

    public static boolean delayed(@NonNull Player player) {
        return ((CraftPlayer) player).getHandle().gameMode.hasDelayedDestroy;
    }

    public static boolean canDig(@NonNull Player player, int x, int y, int z, boolean settlement) {
        val handle = ((CraftPlayer) player).getHandle();
        val pos = new BlockPos(x, y, z);
        return handle.isWithinBlockInteractionRange(pos, 1.0)
            && (!settlement || !handle.level().getServer().isUnderSpawnProtection(handle.level(), pos, handle))
            && handle.level().mayInteract(handle, pos);
    }
}
