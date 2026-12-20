package pers.neige.engine.item;

import lombok.NonNull;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTNumber;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagString;
import org.jetbrains.annotations.Nullable;

/** Paper v1_20_R1 uses Spigot field names. NBT is used only to fetch raw tag values. */
public final class ItemComponentView extends LegacyItemView<NBTBase> {
    private final net.minecraft.world.item.@Nullable ItemStack stack;

    public ItemComponentView(@Nullable NBTTagCompound root) { this(root, null); }

    public ItemComponentView(@Nullable NBTTagCompound root, net.minecraft.world.item.@Nullable ItemStack stack) {
        super(root);
        this.stack = stack;
    }

    @Override protected @Nullable String intrinsic(@NonNull String id) {
        if (stack == null) return null;
        return switch (id) {
            case "max_stack_size" -> Integer.toString(stack.g());
            case "max_damage" -> stack.l() == 0 ? null : Integer.toString(stack.l());
            case "rarity" -> stack.C().name().toLowerCase(java.util.Locale.ROOT);
            default -> null;
        };
    }

    @Override protected @Nullable NBTBase child(@NonNull NBTBase tag, @NonNull String key) {
        return tag instanceof NBTTagCompound compound ? compound.c(key) : null;
    }

    @Override protected @Nullable String literal(@NonNull NBTBase tag) {
        return tag instanceof NBTTagString ? tag.m_() : null;
    }

    @Override protected @NonNull String value(@NonNull NBTBase tag) {
        return tag instanceof NBTNumber numeric ? numeric.l().toString() : tag.m_();
    }
}
