package pers.neige.engine.client.gui.interfaceview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.ScreenEvent;
import lombok.Getter;
import lombok.NonNull;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import pers.neige.engine.client.platform.ClientAccess;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.OriginalScreenInfo;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiTargetData;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;

/** Replaces selected vanilla screens and the player-list surface with engine GUIs. */
@Getter
public final class InterfaceManager {
    public static final @NonNull Identifier TAB_LAYER_ID =
        Identifier.fromNamespaceAndPath("neigeengine", "tab_interface");
    private final @NonNull Map<String, GuiData> definitions = new LinkedHashMap<>();
    private @Nullable GuiScreen tab;
    private @NonNull String tabId = "";
    private @Nullable Screen originalScreen;
    private @Nullable GuiScreen replacement;
    private @NonNull String originalType = "";
    private long replacements;
    private @NonNull String lastTarget = "";
    private @Nullable Screen host;
    private @Nullable GuiScreen decoration, hotbar;
    private @Nullable NativeSurface surface, bar;
    private @Nullable ContainerPanel containerPanel;
    private @Nullable Target hotbarTarget;
    private @NonNull String decorated = "";
    private int decorationFrames, hotbarFrames;

    public void update(@NonNull NbtCompound data) {
        closeTab();
        closeDecoration();
        if (hotbar != null) hotbar.closeResources();
        bar = null;
        hotbar = null;
        hotbarFrames = 0;
        hotbarTarget = null;
        definitions.clear();
        NbtCompound values = data.getCompound("mappings");
        if (values == null) return;
        for (Map.Entry<String, NbtTag> entry : values.values().entrySet()) {
            if (entry.getValue().type() != NbtTag.Type.COMPOUND) continue;
            try {
                val gui = GuiData.fromNbt((NbtCompound) entry.getValue().value());
                if (gui.target().active()) definitions.put(entry.getKey(), gui);
            } catch (Throwable ignored) {
                // A malformed interface must not disable other interface definitions.
            }
        }
        hotbarTarget = definitions.entrySet().stream()
            .filter(entry -> "hotbar".equals(entry.getValue().target().type()))
            .map(entry -> new Target(entry.getKey(), entry.getValue()))
            .max(Comparator.comparingInt(target -> target.data.target().priority())).orElse(null);
        val screen = Minecraft.getInstance().gui.screen();
        if (screen != null && !(screen instanceof GuiScreen)) {
            val target = findTarget(screen);
            if (target != null && decorate(target.data.target().type())) attach(screen, target);
        }
    }

    @SubscribeEvent
    public void opening(@NonNull ScreenEvent.Opening event) {
        closeDecoration();
        val screen = event.getNewScreen();
        if (screen == null || screen instanceof GuiScreen) return;
        if (screen instanceof AbstractContainerScreen<?> container && !(screen instanceof InventoryScreen)) {
            containerPanel = ContainerPanel.open(container);
            if (containerPanel != null) {
                host = screen;
                return;
            }
        }
        val target = findTarget(screen);
        if (target == null) return;
        if (decorate(target.data.target().type())) {
            attach(screen, target);
            return;
        }
        val next = GuiScreen.interfaceScreen(target.data,
            OriginalScreenInfo.capture(screen, target.data.target().type()));
        originalScreen = screen;
        replacement = next;
        originalType = target.data.target().type();
        event.setNewScreen(next);
        replacements++;
        lastTarget = target.data.target().type();
    }

    private static boolean decorate(@NonNull String type) {
        return switch (type) {
            case "chat", "furnace", "death", "loading" -> true;
            default -> false;
        };
    }

    private void attach(@NonNull Screen screen, @NonNull Target target) {
        try {
            host = screen;
            decorated = target.data.target().type();
            decoration = GuiScreen.interfaceScreen(target.data, OriginalScreenInfo.capture(screen, decorated));
            if (target.data.target().replace()) surface = new NativeSurface(decorated, decoration, host);
            lastTarget = decorated;
        } catch (RuntimeException invalid) {
            closeDecoration();
        }
    }

    private void closeDecoration() {
        if (containerPanel != null) {
            containerPanel.close();
            containerPanel = null;
        }
        if (surface != null) surface.release();
        surface = null;
        if (decoration != null) decoration.closeResources();
        decoration = null;
        host = null;
        decorated = "";
        decorationFrames = 0;
    }

    @SubscribeEvent
    public void renderDecoration(@NonNull ScreenEvent.Render.Post event) {
        if (surface != null || decoration == null || host != event.getScreen()) return;
        decoration.renderInterface(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), 4);
        decorationFrames++;
    }

    @SubscribeEvent
    public void renderHotbar(@NonNull RenderGuiLayerEvent.Post event) {
        if (bar != null || hotbar == null || !VanillaGuiLayers.HOTBAR.equals(event.getName())) return;
        if (Minecraft.getInstance().gui.hud.isHidden()) return;
        val graphics = event.getGuiGraphics();
        hotbar.renderInterface(graphics, -1, -1, graphics.guiHeight() - 62 - hotbar.guiHeight());
        hotbarFrames++;
    }

    public boolean replacesChat(@NonNull Screen screen) {
        return screen == host && surface != null && surface.active() && decorated.equals("chat");
    }

    @SubscribeEvent
    public void replaceScreen(@NonNull ScreenEvent.Render.Pre event) {
        if (containerPanel != null && host == event.getScreen()) {
            if (containerPanel.draw(event.getGuiGraphics(), event.getMouseX(), event.getMouseY())) event.setCanceled(true);
            return;
        }
        if (surface == null || host != event.getScreen()) return;
        if (surface.draw(event.getGuiGraphics(), event.getMouseX(), event.getMouseY()) && !decorated.equals("chat")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void replaceHotbar(@NonNull RenderGuiLayerEvent.Pre event) {
        if (bar == null || !VanillaGuiLayers.HOTBAR.equals(event.getName())) return;
        if (Minecraft.getInstance().gui.hud.isHidden()) return;
        if (bar.draw(event.getGuiGraphics(), -1, -1)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void nativePress(@NonNull ScreenEvent.MouseButtonPressed.Pre event) {
        if (host == event.getScreen() && containerPanel != null
                && containerPanel.press(event.getMouseButtonEvent(),event.isDoubleClick())) {
            event.setCanceled(true);
            return;
        }
        if (surface != null && surface.active() && host == event.getScreen()
            && surface.press(event.getMouseButtonEvent(), event.isDoubleClick())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void nativeDrag(@NonNull ScreenEvent.MouseDragged.Pre event) {
        if (host == event.getScreen() && containerPanel != null
                && containerPanel.drag(event.getMouseButtonEvent(),event.getDragX(),event.getDragY())) {
            event.setCanceled(true);
            return;
        }
        if (surface != null && surface.active() && host == event.getScreen()
            && surface.drag(event.getMouseButtonEvent(), event.getDragX(), event.getDragY())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void nativeUp(@NonNull ScreenEvent.MouseButtonReleased.Pre event) {
        if (host == event.getScreen() && containerPanel != null
                && containerPanel.up(event.getMouseButtonEvent())) {
            event.setCanceled(true);
            return;
        }
        if (surface != null && surface.active() && host == event.getScreen()
            && surface.up(event.getMouseButtonEvent())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void containerWheel(@NonNull ScreenEvent.MouseScrolled.Pre event) {
        if (host == event.getScreen() && containerPanel != null
                && containerPanel.scroll(event.getMouseX(), event.getMouseY(), event.getScrollDeltaX(), event.getScrollDeltaY()))
            event.setCanceled(true);
    }

    public void registerLayer(@NonNull RegisterGuiLayersEvent event) {
        ClientAccess.tab(event, this);
    }

    public void tick(ClientTickEvent.@NonNull Post event) {
        val client = Minecraft.getInstance();
        if (containerPanel != null && client.gui.screen() != host) closeDecoration();
        if (decoration != null) {
            if (client.gui.screen() == host) {
                decoration.updateOriginalScreen(OriginalScreenInfo.capture(host, decorated));
                if (surface != null) decoration.tick();
            }
            else closeDecoration();
        }
        if (hotbarTarget != null && client.player != null) {
            val info = OriginalScreenInfo.hotbar(client.player.getInventory());
            if (hotbar == null) {
                try {
                    hotbar = GuiScreen.interfaceScreen(hotbarTarget.data, info);
                    if (hotbarTarget.data.target().replace()) bar = new NativeSurface("hotbar", hotbar, null);
                } catch (RuntimeException invalid) {
                    hotbarTarget = null;
                }
            } else {
                hotbar.updateOriginalScreen(info);
                if (bar != null) hotbar.tick();
            }
        } else if (hotbar != null) {
            hotbar.closeResources();
            hotbar = null;
            bar = null;
            hotbarFrames = 0;
        }
        if (replacement != null && client.gui.screen() == replacement && originalScreen != null) {
            replacement.updateOriginalScreen(OriginalScreenInfo.capture(originalScreen, originalType,
                client.player == null ? null : client.player.containerMenu));
        } else if (replacement != null && client.gui.screen() != replacement) {
            originalScreen = null;
            replacement = null;
            originalType = "";
        }
        boolean showTab = client.player != null && client.options.keyPlayerList.isDown();
        if (!showTab) {
            closeTab();
            return;
        }
        val target = findTabTarget();
        if (target == null) {
            closeTab();
            return;
        }
        if (tab == null || !target.id.equals(tabId)) {
            closeTab();
            tab = GuiScreen.interfaceScreen(target.data, OriginalScreenInfo.captureTab(client));
            tabId = target.id;
            lastTarget = "tab";
        }
        tab.updateOriginalScreen(OriginalScreenInfo.captureTab(client));
    }

    public @NonNull String stateJson() {
        String tabState = tab == null ? "null" : tab.agentTestStateJson();
        return "{\"mappings\":" + definitions.size() + ",\"active-tab\":" + (tab != null)
            + ",\"decorated\":\"" + decorated + "\",\"decoration-frames\":" + decorationFrames
            + ",\"native\":" + (surface == null ? "null" : surface.state())
            + ",\"native-hotbar\":" + (bar == null ? "null" : bar.state())
            + ",\"decoration\":" + (decoration == null ? "null" : decoration.agentTestStateJson())
            + ",\"hotbar-frames\":" + hotbarFrames + ",\"hotbar\":" + (hotbar == null ? "null" : hotbar.agentTestStateJson())
            + ",\"tab-gui\":\"" + escape(tabId) + "\",\"replacements\":" + replacements
            + ",\"last-target\":\"" + escape(lastTarget) + "\",\"tab-state\":" + tabState + "}";
    }

    public void renderTab(@NonNull GuiGraphicsExtractor graphics, float partial) {
        if (tab != null) tab.renderStandalone(graphics, graphics.guiWidth() / 2, graphics.guiHeight() / 2);
    }

    private @Nullable Target findTabTarget() {
        return definitions.entrySet().stream()
            .filter(entry -> "tab".equals(entry.getValue().target().type()))
            .map(entry -> new Target(entry.getKey(), entry.getValue()))
            .max(Comparator.comparingInt(target -> target.data.target().priority()))
            .orElse(null);
    }

    private @Nullable Target findTarget(@NonNull Screen screen) {
        val matches = new ArrayList<Target>();
        for (val entry : definitions.entrySet()) {
            val target = entry.getValue().target();
            if ("tab".equals(target.type()) || !matchesType(screen, target.type())) continue;
            if (matchesFilter(screen, target)) matches.add(new Target(entry.getKey(), entry.getValue()));
        }
        return matches.stream().max(Comparator.comparingInt(target -> target.data.target().priority())).orElse(null);
    }

    private boolean matchesType(@NonNull Screen screen, @NonNull String type) {
        return switch (type) {
            case "esc", "pause" -> screen instanceof PauseScreen;
            case "chat" -> screen instanceof net.minecraft.client.gui.screens.ChatScreen;
            case "furnace" -> screen instanceof net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen<?>;
            case "death" -> screen instanceof net.minecraft.client.gui.screens.DeathScreen;
            case "loading" -> screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
                || screen instanceof net.minecraft.client.gui.screens.ProgressScreen;
            case "inventory", "player-inventory" -> screen instanceof InventoryScreen
                || screen.getClass().getSimpleName().toLowerCase().contains("creativeinventory");
            case "chest", "container" -> screen instanceof AbstractContainerScreen<?>
                && !(screen instanceof InventoryScreen);
            case "screen", "generic" -> true;
            default -> false;
        };
    }

    private boolean matchesFilter(@NonNull Screen screen, @NonNull GuiTargetData target) {
        if (target.match().isBlank()) return true;
        val title = screen.getTitle() == null ? "" : screen.getTitle().getString();
        val simple = screen.getClass().getSimpleName();
        val full = screen.getClass().getName();
        val menu = screen instanceof AbstractContainerScreen<?> container
            ? container.getMenu().getClass().getSimpleName() : "";
        val actual = target.match().toLowerCase(java.util.Locale.ROOT);
        return matchesOne(title, actual, target.matchMode()) || matchesOne(simple, actual, target.matchMode())
            || matchesOne(full, actual, target.matchMode()) || matchesOne(menu, actual, target.matchMode());
    }

    private boolean matchesOne(@Nullable String value, @NonNull String expected, @NonNull String mode) {
        val actual = value == null ? "" : value.toLowerCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "exact" -> actual.equals(expected);
            case "regex" -> actual.matches(expected);
            default -> actual.contains(expected);
        };
    }

    private void closeTab() {
        if (tab != null) tab.closeResources();
        tab = null;
        tabId = "";
    }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record Target(@NonNull String id, @NonNull GuiData data) {
    }
}
