package pers.neige.engine.client.gui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.node.NodeResolver;
import pers.neige.engine.common.gui.GuiRefreshData;
import pers.neige.engine.common.nbt.ItemNodeQuery;
import org.jetbrains.annotations.Nullable;

/** Small per-session cache that separates evaluator refreshes from drawing. */
@Getter
public final class GuiRefreshController {
    private final @NonNull GuiRefreshData policy;
    private final @NonNull Map<String, Object> values = new LinkedHashMap<>();
    private final @NonNull Map<String, Object> sections = new LinkedHashMap<>();
    private long nodeRevision = NodeResolver.configuredRevision();
    private final @NonNull Map<String, Map<String, Object>> componentValues = new LinkedHashMap<>();
    private final @NonNull Map<String, GuiRefreshData> componentPolicies = new LinkedHashMap<>();
    private final @NonNull Map<String, Long> componentTicks = new LinkedHashMap<>();
    private final @NonNull Map<String, Long> componentFrames = new LinkedHashMap<>();
    private long lastTick = Long.MIN_VALUE;
    private long lastFrame = Long.MIN_VALUE;
    private long ticks;
    private long frames;
    @Getter(lombok.AccessLevel.NONE) private @Nullable Function<ItemNodeQuery, String> tooltip;
    @Getter(lombok.AccessLevel.NONE) private boolean itemRead;

    void renderTooltip(@NonNull Function<ItemNodeQuery, String> lookup, @NonNull Runnable draw) {
        tooltip = lookup;
        try {
            draw.run();
        } finally {
            tooltip = null;
            // The same screen may render two identical-looking stacks with different tags.
            // Leave the refresh policy of tooltips that never read an item unchanged.
            if (itemRead) {
                itemRead = false;
                invalidate();
                sections.clear();
            }
        }
    }

    @Nullable String tooltipValue(@NonNull ItemNodeQuery query) {
        if (tooltip == null) return null;
        itemRead = true;
        return tooltip.apply(query);
    }

    public GuiRefreshController(@Nullable GuiRefreshData policy) {
        this.policy = policy == null ? GuiRefreshData.DEFAULT : policy;
    }

    public void tick() {
        ticks++;
        if ("tick".equals(policy.mode()) && ticks != lastTick) {
            values.clear();
            lastTick = ticks;
        } else if ("tick-cooldown".equals(policy.mode())
            && (lastTick == Long.MIN_VALUE || ticks - lastTick >= policy.tickCooldown())) {
            values.clear();
            lastTick = ticks;
        }
        for (Map.Entry<String, GuiRefreshData> entry : componentPolicies.entrySet()) {
            GuiRefreshData current = entry.getValue();
            if ("tick".equals(current.mode())) {
                componentValues.remove(entry.getKey());
                componentTicks.put(entry.getKey(), ticks);
            } else if ("tick-cooldown".equals(current.mode())
                && (componentTicks.get(entry.getKey()) == null
                    || ticks - componentTicks.get(entry.getKey()) >= current.tickCooldown())) {
                componentValues.remove(entry.getKey());
                componentTicks.put(entry.getKey(), ticks);
            }
        }
    }

    public void frame() {
        frames++;
        if ("frame".equals(policy.mode()) && frames != lastFrame) {
            values.clear();
            lastFrame = frames;
        } else if ("frame-cooldown".equals(policy.mode())
            && (lastFrame == Long.MIN_VALUE || frames - lastFrame >= policy.frameCooldown())) {
            values.clear();
            lastFrame = frames;
        }
        for (Map.Entry<String, GuiRefreshData> entry : componentPolicies.entrySet()) {
            GuiRefreshData current = entry.getValue();
            if ("frame".equals(current.mode())) {
                componentValues.remove(entry.getKey());
                componentFrames.put(entry.getKey(), frames);
            } else if ("frame-cooldown".equals(current.mode())
                && (componentFrames.get(entry.getKey()) == null
                    || frames - componentFrames.get(entry.getKey()) >= current.frameCooldown())) {
                componentValues.remove(entry.getKey());
                componentFrames.put(entry.getKey(), frames);
            }
        }
    }

    public void invalidate() {
        values.clear();
        componentValues.clear();
    }

    // Already open screens and HUDs may use a manual refresh policy across a catalog reload.
    public @NonNull Map<String, Object> sectionCache() {
        long current = NodeResolver.configuredRevision();
        if (current != nodeRevision) {
            nodeRevision = current;
            sections.clear();
            invalidate();
        }
        return sections;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public <T> T cached(@NonNull String key, @NonNull Supplier<T> supplier) {
        sectionCache();
        if (values.containsKey(key)) return (T) values.get(key);
        T result = supplier.get();
        values.put(key, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public <T> T cached(@NonNull String componentId, @Nullable GuiRefreshData componentPolicy,
                       @NonNull String key, @NonNull Supplier<T> supplier) {
        sectionCache();
        val effective = componentPolicy == null ? policy : componentPolicy;
        if (!componentPolicies.containsKey(componentId)) {
            componentPolicies.put(componentId, effective);
            if ("tick".equals(effective.mode()) || "tick-cooldown".equals(effective.mode())) {
                componentTicks.put(componentId, ticks);
            }
            if ("frame".equals(effective.mode()) || "frame-cooldown".equals(effective.mode())) {
                componentFrames.put(componentId, frames);
            }
        }
        val bucket = componentValues.computeIfAbsent(componentId,
            ignored -> new LinkedHashMap<>());
        if (bucket.containsKey(key)) return (T) bucket.get(key);
        T result = supplier.get();
        bucket.put(key, result);
        return result;
    }

    @NonNull
    public String mode() {
        return policy.mode();
    }

    public long tickCooldown() {
        return policy.tickCooldown();
    }

    public long frameCooldown() {
        return policy.frameCooldown();
    }
}
