package pers.neige.engine.common.gui;

import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Server-authoritative display state for one mapped slot component. */
public record GuiSlotData(String identifier, String item, int count) {
    public GuiSlotData(@Nullable String identifier, @Nullable String item, int count) {
        this.identifier = identifier == null ? "" : identifier;
        this.item = item == null || item.isEmpty() ? "minecraft:air" : item;
        this.count = Math.max(0, count);
    }

    public boolean empty() {
        return count <= 0 || "minecraft:air".equals(item);
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound().putString("identifier", identifier);
        if (!empty()) {
            tag.putString("item", item);
            tag.putInt("count", count);
        }
        return tag;
    }

    @NonNull
    public static GuiSlotData fromNbt(@Nullable NbtCompound tag) {
        if (tag == null) return new GuiSlotData("", "minecraft:air", 0);
        return new GuiSlotData(tag.getString("identifier", ""), tag.getString("item", "minecraft:air"),
            tag.getInt("count", 0));
    }

    @Override
    @NonNull
    public String identifier() {
        return identifier;
    }

    @Override
    @NonNull
    public String item() {
        return item;
    }
}
