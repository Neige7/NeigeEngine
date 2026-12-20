package pers.neige.engine.utils.condition.item;

import java.util.List;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.item.ItemComponentView;
import pers.neige.engine.platform.ServerAccess;
import pers.neige.neigeitems.utils.ItemUtils;

/** Lazy item information view shared by single and batch matching. */
public interface ItemSource {
    @Nullable String getName();
    @NonNull List<String> getLore();
    @NonNull String getMaterial();
    @NonNull String getDamage();
    @NonNull String getAmount();
    @Nullable String getNbt(@NonNull String path);
    default @Nullable String getName(boolean ignoreColor) { return getName(); }
    default @NonNull List<String> getLore(boolean ignoreColor) { return getLore(); }
    default @Nullable String getComponent(@NonNull String path) { return null; }
    default @Nullable Boolean hasComponent(@NonNull String path) { return null; }

    @RequiredArgsConstructor
    final class ItemStackSource implements ItemSource {
        private final @NonNull ItemStack itemStack;
        private @Nullable ItemComponentView components;

        private @NonNull ItemComponentView view() {
            if (components == null) {
                components = ServerAccess.item(itemStack);
            }
            return components;
        }

        @Override
        public @Nullable String getName() { return getName(false); }

        @Override
        public @NonNull List<String> getLore() { return getLore(false); }

        @Override
        public @Nullable String getName(boolean ignoreColor) { return view().name(ignoreColor); }

        @Override
        public @NonNull List<String> getLore(boolean ignoreColor) { return view().lore(ignoreColor); }

        @Override
        public @Nullable String getComponent(@NonNull String path) { return view().component(path); }

        @Override
        public @Nullable Boolean hasComponent(@NonNull String path) { return view().exists(path); }

        @Override
        public @NonNull String getMaterial() {
            return this.itemStack.getType().name();
        }

        @Override
        public @NonNull String getDamage() {
            try {
                return Integer.toString(ItemUtils.getDamage(this.itemStack));
            } catch (Throwable ignored) {
                return "0";
            }
        }

        @Override
        public @NonNull String getAmount() {
            return Integer.toString(this.itemStack.getAmount());
        }

        @Override
        public @Nullable String getNbt(@NonNull String path) { return view().nbt(path); }
    }
}
