package pers.neige.engine.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Per-surface cache for read-only display items received from the server. Clear on surface close. */
public final class SurfaceItems {
    static final int MAX_ENCODED = 16384;
    private record Cached(String source, ItemStack item) {}
    private final Map<String,Cached> items = new LinkedHashMap<>();
    public void clear() { items.clear(); }

    /** Returns a borrowed item for painting. Do not store it in the player's inventory. */
    public ItemStack get(String key, String value) {
        if (value == null || value.isBlank() || value.length() > MAX_ENCODED || key.length() > 64) {
            items.remove(key);
            return ItemStack.EMPTY;
        }
        Cached prior = items.get(key);
        if (prior != null && prior.source.equals(value)) return prior.item;
        if (prior == null && items.size() >= 128) items.remove(items.keySet().iterator().next());
        ItemStack item = decode(value);
        items.put(key,new Cached(value,item));
        return item;
    }
    private static ItemStack decode(String value) {
        var level = Minecraft.getInstance().level;
        if (level == null) return ItemStack.EMPTY;
        try (var bytes = new ByteArrayInputStream(Base64.getDecoder().decode(value))) {
            var nbt = NbtIo.readCompressed(bytes, NbtAccounter.create(524288L));
            var context = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            return ItemStack.CODEC.parse(context,nbt).result().orElse(ItemStack.EMPTY);
        } catch (IOException | RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }
}
