package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import java.util.List;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.platform.ClientAccess;

public final class ItemComponent extends GuiComponent {
    private final boolean tooltipItem;
    private final ItemDisplay display;
    private final String materialVariable;
    private String cacheKey;
    private boolean hovered;
    private Frame frame;

    private record Frame(Object level, Object player, Object menu, long sequence, GuiBounds bounds,
                         ItemDisplay.Value value, ItemStack original, ItemStack stack) {}

    public ItemComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
        tooltipItem = "<tooltip-item>".equals(jsonValue(object, "item", null));
        display = ItemDisplay.enabled(object) ? new ItemDisplay(object) : null;
        materialVariable = tooltipItem ? null : ItemDisplay.variable(object.get("item"));
    }

    public boolean preview() { return display != null; }

    public boolean shown(GuiComponentContext context) {
        return display == null || display.shown(context::resolveClientValue);
    }

    /** A screen-local ordinal keeps cache keys short even for deeply nested components. */
    public void beginFrame(int index, boolean hovered) {
        frame = null;
        if (cacheKey == null) cacheKey = "item:" + index;
        this.hovered = hovered;
    }

    @Override
    public boolean serverActionEnabled(@NonNull String action) {
        return display == null ? super.serverActionEnabled(action) : getServerActions().contains(action);
    }

    @Override
    public @NonNull String item(@NonNull GuiComponentContext context) {
        if (display != null) return display.material(context::resolveClientValue);
        if (materialVariable != null && !context.evaluatorSections().containsKey(materialVariable)) {
            String value = context.resolveClientValue(materialVariable);
            if (value != null) return value;
        }
        return super.item(context);
    }

    @Override
    public int count(@NonNull GuiComponentContext context) {
        return display == null ? super.count(context) : display.count(context::resolveClientValue);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds, int mouseX, int mouseY) {
        if (tooltipItem) context.drawTooltipItem(graphics, bounds, item(context), count(context));
        else if (display == null) context.drawItem(graphics, bounds, item(context), count(context));
        else if (context instanceof GuiScreen screen && cacheKey != null) renderPreview(screen, graphics, bounds);
    }

    private void renderPreview(GuiScreen screen, GuiGraphicsExtractor graphics, GuiBounds bounds) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gui.screen() != screen || screen.isDisposed()) return;
        var value = display.resolve(screen::resolveClientValue);
        if (value == null) return;
        ItemStack original = null;
        ItemStack stack;
        if (value.encoded() != null) {
            stack = screen.getSurfaceItems().get(cacheKey, value.encoded());
            // A deferred tooltip from a previous frame must not match a reused cache entry.
            if (hovered && value.tooltip()) stack = stack.copy();
        } else if (value.slot() >= 0) {
            var inventory = mc.player.getInventory();
            if (value.slot() >= inventory.getContainerSize()) return;
            original = inventory.getItem(value.slot());
            stack = original.copy();
        } else {
            var id = Identifier.tryParse(value.material());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return;
            stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id), value.count());
        }
        if (stack.isEmpty() && !value.acceptsEmpty()) return;
        var icon = value.icon(bounds.width(), bounds.height());
        if (icon == null && value.draw() && !stack.isEmpty()) return;
        paint(screen, graphics, bounds, hovered && !value.mark(), value.mark());
        if (icon != null && !stack.isEmpty()) draw(screen, graphics, bounds, stack, icon, value);
        frame = new Frame(mc.level, mc.player, mc.player.containerMenu, screen.getLastUpdateSequence(),
            bounds, value, original, stack);
    }

    private void draw(GuiScreen screen, GuiGraphicsExtractor graphics, GuiBounds box, ItemStack stack,
                      ItemDisplay.Icon icon, ItemDisplay.Value value) {
        var font = screen.fontRenderer();
        graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
        try {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(box.x() + icon.x(), box.y() + icon.y());
                graphics.pose().scale(icon.scale(), icon.scale());
                graphics.item(stack, 0, 0);
                if (value.decorations()) graphics.itemDecorations(font, stack, 0, 0, icon.countLabel());
            } finally {
                graphics.pose().popMatrix();
            }
            String badge = value.badge();
            if (badge == null || badge.isEmpty()) return;
            int width = Math.max(1, font.width(badge));
            float scale = Math.min(1f, Math.min((box.width() - 1f) / width, (box.height() - 1f) / font.lineHeight));
            if (scale <= 0) return;
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(box.x() + box.width() - 1 - width * scale, box.y() + box.height() - font.lineHeight * scale);
                graphics.pose().scale(scale, scale);
                graphics.text(font, badge, 0, 0, -1, true);
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            graphics.disableScissor();
        }
    }

    public boolean current(GuiScreen screen) {
        var mc = Minecraft.getInstance();
        var f = frame;
        if (f == null || screen.isDisposed() || mc.gui.screen() != screen || mc.gui.overlay() != null
            || mc.level != f.level || mc.player != f.player || mc.player.containerMenu != f.menu
            || f.sequence != screen.getLastUpdateSequence() || !f.bounds.equals(screen.bounds(this))
            || !f.value.current(screen::resolveClientValue)) return false;
        if (f.original == null) return true;
        var inventory = mc.player.getInventory();
        return f.value.slot() < inventory.getContainerSize() && inventory.getItem(f.value.slot()) == f.original
            && ItemStack.matches(f.stack, f.original);
    }

    public @Nullable List<String> tooltipLines(GuiScreen screen, ItemStack stack) {
        var f = frame;
        var player = Minecraft.getInstance().player;
        if (f == null || player == null || screen.getComponents().get(id()) != this) return null;
        return f.value.tooltipLines(f.stack, stack, hovered, !player.containerMenu.getCarried().isEmpty(),
            ClientAccess.hidesPreviewTooltip(f.stack), () -> screen.isItemPreviewCurrent(id()));
    }

    public void tooltip(GuiScreen screen, GuiGraphicsExtractor graphics, int x, int y) {
        var f = frame;
        if (f == null) return;
        var lines = tooltipLines(screen, f.stack);
        if (lines != null) ClientAccess.previewTooltip(graphics, screen.fontRenderer(), f.stack, lines, x, y);
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
