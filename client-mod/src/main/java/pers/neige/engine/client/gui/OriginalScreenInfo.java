package pers.neige.engine.client.gui;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Read-only snapshot of the vanilla surface replaced by an engine GUI. */
public final class OriginalScreenInfo {
    @Getter
    private final @NonNull Map<String, String> values;

    private OriginalScreenInfo(Map<String, String> values) {
        this.values = Map.copyOf(values);
    }

    public static @NonNull OriginalScreenInfo capture(@Nullable Screen screen, @Nullable String targetType) {
        AbstractContainerMenu menu = screen instanceof AbstractContainerScreen<?> container
            ? container.getMenu() : null;
        return capture(screen, targetType, menu);
    }

    public static @NonNull OriginalScreenInfo capture(@Nullable Screen screen, @Nullable String targetType,
                                                      @Nullable AbstractContainerMenu menu) {
        val values = new LinkedHashMap<String, String>();
        String className = screen == null ? "" : screen.getClass().getName();
        String title = screen == null || screen.getTitle() == null ? "" : screen.getTitle().getString();
        values.put("type", targetType == null ? "screen" : targetType);
        values.put("class", className);
        values.put("simple-class", screen == null ? "" : screen.getClass().getSimpleName());
        values.put("title", title);
        values.put("width", Integer.toString(screen == null ? 0 : screen.width));
        values.put("height", Integer.toString(screen == null ? 0 : screen.height));
        if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
            values.put("input-focused", Boolean.toString(screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox));
        }
        if (screen instanceof pers.neige.engine.client.mixin.ProgressScreenAccess progress) {
            values.put("progress", Integer.toString(Math.clamp(progress.neigeengine$progress(), 0, 100)));
        } else if (screen instanceof pers.neige.engine.client.mixin.LevelLoadingAccess loading) {
            values.put("progress", Integer.toString(Math.clamp(Math.round(loading.neigeengine$progress() * 100), 0, 100)));
        }
        if (menu instanceof net.minecraft.world.inventory.AbstractFurnaceMenu furnace) {
            values.put("lit", Boolean.toString(furnace.isLit()));
            values.put("cook-progress", Float.toString(furnace.getBurnProgress()));
            values.put("fuel-progress", Float.toString(furnace.getLitProgress()));
            values.put("cook-percent", Integer.toString(Math.round(furnace.getBurnProgress() * 100)));
            values.put("fuel-percent", Integer.toString(Math.round(furnace.getLitProgress() * 100)));
        }
        if (menu != null) {
            values.put("menu-type", menu.getClass().getName());
            values.put("menu-simple-type", menu.getClass().getSimpleName());
            values.put("slot-count", Integer.toString(menu.slots.size()));
            for (int index = 0; index < menu.slots.size(); index++) {
                ItemStack stack = menu.slots.get(index).getItem();
                values.put("slot-" + index + "-item", itemId(stack));
                values.put("slot-" + index + "-count", Integer.toString(stack.getCount()));
            }
        } else {
            values.put("menu-type", "");
            values.put("menu-simple-type", "");
            values.put("slot-count", "0");
        }
        return new OriginalScreenInfo(values);
    }

    public static @NonNull OriginalScreenInfo hotbar(@NonNull net.minecraft.world.entity.player.Inventory inventory) {
        int slot = inventory.getSelectedSlot();
        val stack = inventory.getItem(slot);
        return new OriginalScreenInfo(Map.of("type", "hotbar", "selected-slot", Integer.toString(slot),
            "selected-item", itemId(stack), "selected-count", Integer.toString(stack.getCount())));
    }

    public static @NonNull OriginalScreenInfo captureTab(@NonNull Minecraft client) {
        val values = new LinkedHashMap<String, String>();
        values.put("type", "tab");
        values.put("class", "net.minecraft.client.gui.components.PlayerTabOverlay");
        values.put("simple-class", "PlayerTabOverlay");
        values.put("title", "Player List");
        values.put("menu-type", "");
        values.put("menu-simple-type", "");
        values.put("slot-count", "0");
        int index = 0;
        if (client.player != null && client.player.connection != null) {
            for (var info : client.player.connection.getListedOnlinePlayers()) {
                String name = info.getTabListDisplayName() == null
                    ? profileName(info.getProfile()) : info.getTabListDisplayName().getString();
                values.put("player-" + index + "-name", name);
                values.put("player-" + index + "-uuid", profileId(info.getProfile()));
                values.put("player-" + index + "-latency", Integer.toString(info.getLatency()));
                index++;
            }
        }
        values.put("player-count", Integer.toString(index));
        return new OriginalScreenInfo(values);
    }

    public @Nullable String value(@Nullable String rawKey, @Nullable String argument) {
        if (rawKey == null || rawKey.isBlank()) return null;
        String key = rawKey.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if ("slot-count".equals(key) && (argument == null || argument.isBlank())) {
            return values.get("slot-count");
        }
        if ("slot-item".equals(key) || "slot-count".equals(key) || "slot-amount".equals(key)) {
            Integer index = integer(argument);
            if (index == null) return null;
            return values.get("slot-" + index + ("slot-item".equals(key) ? "-item" : "-count"));
        }
        if (key.startsWith("player-") && !values.containsKey(key)) return values.get(key);
        return values.get(key);
    }

    public @NonNull Map<String, String> values() {
        return values;
    }

    private static @Nullable Integer integer(@Nullable String value) {
        try { return value == null ? null : Integer.parseInt(value); }
        catch (NumberFormatException ignored) { return null; }
    }

    private static @NonNull String itemId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "minecraft:air";
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "minecraft:air" : id.toString();
    }

    private static @NonNull String profileName(@Nullable Object profile) {
        return profileValue(profile, "name", "getName");
    }

    private static @NonNull String profileId(@Nullable Object profile) {
        return profileValue(profile, "id", "getId");
    }

    private static @NonNull String profileValue(@Nullable Object profile, @NonNull String... methodNames) {
        if (profile == null) return "";
        for (String methodName : methodNames) {
            try {
                Object value = profile.getClass().getMethod(methodName).invoke(profile);
                if (value != null) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) {
                // Authlib changed GameProfile accessors between supported mappings.
            }
        }
        return profile.toString();
    }
}
