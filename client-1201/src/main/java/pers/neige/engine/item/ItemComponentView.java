package pers.neige.engine.item;

import java.util.function.Supplier;
import lombok.Getter;
import lombok.NonNull;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class ItemComponentView extends LegacyItemView<Tag> {
    @Getter private final @NonNull ItemStack stack;

    public ItemComponentView(@NonNull ItemStack stack, @NonNull Supplier<RegistryAccess> unused) {
        super(stack.getTag());
        this.stack = stack;
    }

    @Override protected @Nullable String intrinsic(@NonNull String id) {
        return switch (id) {
            case "max_stack_size" -> Integer.toString(stack.getMaxStackSize());
            case "max_damage" -> stack.getMaxDamage() == 0 ? null : Integer.toString(stack.getMaxDamage());
            case "rarity" -> stack.getRarity().name().toLowerCase(java.util.Locale.ROOT);
            default -> null;
        };
    }

    @Override protected @Nullable Tag child(@NonNull Tag tag, @NonNull String key) {
        return tag instanceof CompoundTag compound ? compound.get(key) : null;
    }

    @Override protected @Nullable String literal(@NonNull Tag tag) {
        return tag instanceof StringTag ? tag.getAsString() : null;
    }

    @Override protected @NonNull String value(@NonNull Tag tag) {
        return tag instanceof NumericTag numeric ? numeric.getAsNumber().toString() : tag.getAsString();
    }
}
