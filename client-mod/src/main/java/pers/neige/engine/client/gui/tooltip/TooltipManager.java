package pers.neige.engine.client.gui.tooltip;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import lombok.Getter;
import lombok.NonNull;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.platform.ClientAccess;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;
import pers.neige.engine.item.ItemComponentView;

/** Replaces selected vanilla item tooltips with the shared GUI renderer. */
@Getter
public final class TooltipManager {
    private final @NonNull Map<String, TooltipMapping> definitions = new LinkedHashMap<>();
    private final @NonNull Map<String, TooltipMapping> rules = new LinkedHashMap<>();
    private @NonNull Map<String, Map<String, Object>> namedConditions = Map.of();
    private @NonNull ClientItemCondition.Catalog catalog = new ClientItemCondition.Catalog(namedConditions);
    private @Nullable GuiScreen active;
    private @NonNull String activeItem = "";
    private boolean renderedSinceTick;
    private long lastRenderNanos;
    private long renderCalls;
    private long mappingHits;
    private @NonNull String lastItem = "";
    private @NonNull String lastRule = "";
    private boolean lastMatched;
    private @NonNull String lastError = "";

    public void update(@NonNull NbtCompound data) {
        closeActive();
        lastItem = "";
        lastRule = "";
        lastMatched = false;
        definitions.clear();
        rules.clear();
        val values = new LinkedHashMap<String, Map<String, Object>>();
        for (val key : java.util.List.of("conditions", "component-conditions")) {
            val conditionTag = data.getCompound(key);
            if (conditionTag == null) continue;
            for (Map.Entry<String, NbtTag> entry : conditionTag.values().entrySet()) {
                if (entry.getValue().type() == NbtTag.Type.COMPOUND) values.put(entry.getKey(),
                    ((NbtCompound) entry.getValue().value()).toJava());
            }
        }
        namedConditions = values;
        catalog = new ClientItemCondition.Catalog(values);
        for (val key : java.util.List.of("mappings", "component-mappings", "material-mappings", "item-rules")) {
            val mappings = data.getCompound(key);
            if (mappings != null) readMappings(mappings, key.equals("item-rules"));
        }
    }

    private void readMappings(@NonNull NbtCompound mappings, boolean modern) {
        for (Map.Entry<String, NbtTag> entry : mappings.values().entrySet()) {
            if (entry.getValue().type() != NbtTag.Type.COMPOUND) continue;
            try {
                val mapping = (NbtCompound) entry.getValue().value();
                val tag = mapping.getCompound("item-condition");
                val inline = tag == null ? Map.<String, Object>of() : tag.toJava();
                val expression = mapping.getString("rule", "");
                val destination = modern ? rules : definitions;
                destination.put(modern ? entry.getKey() : normalize(entry.getKey()), new TooltipMapping(GuiData.fromNbt(mapping),
                    inline, mapping.getString("condition-id", ""), expression, modern));
            } catch (RuntimeException ignored) {
                // One malformed tooltip must not disable the remaining mappings.
            }
        }
    }

    @SubscribeEvent
    public void render(@NonNull RenderTooltipEvent.Pre event) {
        val stack = event.getItemStack();
        if (stack.isEmpty()) return;
        val itemId = itemId(stack);
        renderCalls++;
        lastItem = itemId;
        lastError = "";
        lastRule = "";
        TooltipMapping mapping = null;
        ItemComponentView view = null;
        if (!rules.isEmpty() || definitions.containsKey(itemId) || definitions.containsKey("*")) {
            view = ClientItemCondition.view(stack);
            for (val entry : rules.entrySet()) {
                if (entry.getValue().matches(view, catalog)) {
                    mapping = entry.getValue();
                    lastRule = entry.getKey();
                    break;
                }
            }
            if (mapping == null) {
                mapping = definitions.get(itemId);
                if (mapping == null || !mapping.matches(view, catalog)) {
                    mapping = definitions.get("*");
                    if (mapping != null && !mapping.matches(view, catalog)) mapping = null;
                }
            }
        }
        lastMatched = mapping != null;
        if (mapping == null) {
            closeActive();
            return;
        }
        val data = mapping.getData();
        mappingHits++;
        try {
            if (active == null || !itemId.equals(activeItem) || !data.id().equals(active.guiId())) {
                closeActive();
                active = GuiScreen.tooltip(data);
                activeItem = itemId;
            }
            ClientAccess.tooltip(event, active, view);
            renderedSinceTick = true;
            lastRenderNanos = System.nanoTime();
            event.setCanceled(true);
        } catch (Throwable error) {
            lastError = error.getClass().getName() + ":" + String.valueOf(error.getMessage());
            closeActive();
        }
    }

    public void tick(ClientTickEvent.@NonNull Post event) {
        // The tooltip event and the test bridge snapshot may run on adjacent
        // render/tick phases. Keep the last valid view for a short grace
        // period instead of making the state appear inactive between frames.
        if (!renderedSinceTick && lastRenderNanos != 0
            && System.nanoTime() - lastRenderNanos > 500_000_000L) closeActive();
        renderedSinceTick = false;
    }

    public @NonNull String stateJson() {
        StringBuilder result = new StringBuilder("{\"active\":").append(active != null)
            .append(",\"mappings\":").append(definitions.size() + rules.size())
            .append(",\"last-rule\":\"").append(escape(lastRule)).append('"')
            .append(",\"render-calls\":").append(renderCalls)
            .append(",\"mapping-hits\":").append(mappingHits)
            .append(",\"last-item\":\"").append(escape(lastItem)).append('"')
            .append(",\"last-matched\":").append(lastMatched)
            .append(",\"last-error\":\"").append(escape(lastError)).append('"');
        if (active != null) result.append(",\"gui\":\"").append(escape(active.guiId()))
            .append("\",\"item\":\"").append(escape(activeItem))
            .append("\",\"view\":").append(active.tooltipStateJson());
        return result.append('}').toString();
    }

    private void closeActive() {
        if (active != null) active.closeResources();
        active = null;
        activeItem = "";
        lastRenderNanos = 0;
    }

    private static @NonNull String itemId(@NonNull ItemStack stack) {
        val key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? "minecraft:air" : key.toString();
    }

    private static @NonNull String normalize(@Nullable String value) {
        val id = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        return id.contains(":") || "*".equals(id) ? id : "minecraft:" + id;
    }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
