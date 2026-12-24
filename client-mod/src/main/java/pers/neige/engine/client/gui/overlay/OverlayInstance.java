package pers.neige.engine.client.gui.overlay;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import pers.neige.engine.client.gui.render.UiDraw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.gui.GuiRefreshController;
import pers.neige.engine.client.gui.GuiComponentTransform;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.gui.component.GuiComponentFactory;
import pers.neige.engine.client.gui.component.UiSlotStyle;
import pers.neige.engine.client.gui.motion.UiMotionEngine;
import pers.neige.engine.client.gui.render.UiRenderContext;
import pers.neige.engine.client.gui.render.UiStageScaler;
import pers.neige.engine.client.gui.render.UiTextureSpec;
import pers.neige.engine.client.media.MediaManager;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiOverlayData;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.client.network.GuiActionPayload;

/** One HUD or entity/world-bound GUI instance. */
@Getter
public final class OverlayInstance implements GuiComponentContext, ClientGuiSession, UiRenderContext {
    private static final @NonNull Map<String, Set<Identifier>> HIDDEN_BY_OVERLAY = new ConcurrentHashMap<>();
    private static final @NonNull Set<Identifier> ACTIVE_HIDDEN = ConcurrentHashMap.newKeySet();

    public static boolean isVanillaLayerHidden(@NonNull Identifier id) {
        return ACTIVE_HIDDEN.contains(id);
    }

    public static void clearHiddenLayers() {
        HIDDEN_BY_OVERLAY.clear();
        ACTIVE_HIDDEN.clear();
    }

    private static void rebuildActiveHidden() {
        ACTIVE_HIDDEN.clear();
        for (Set<Identifier> set : HIDDEN_BY_OVERLAY.values()) {
            ACTIVE_HIDDEN.addAll(set);
        }
    }

    private @NonNull String hiddenLayerKey() {
        return guiId + ":" + sessionId;
    }

    private void syncHiddenLayers() {
        if (!opened) return;
        if (!"hud".equals(overlayType)) return;
        String layerKey = hiddenLayerKey();
        String spec = resolveClientValue("ne-hud-hide");
        if (spec == null || spec.isBlank()) {
            if (HIDDEN_BY_OVERLAY.remove(layerKey) != null) rebuildActiveHidden();
            return;
        }
        Set<Identifier> hidden = new HashSet<>();
        for (String raw : spec.split(",")) {
            String key = raw.trim().toLowerCase(Locale.ROOT);
            UiDraw.hide(hidden, key);
        }
        if (hidden.isEmpty()) HIDDEN_BY_OVERLAY.remove(layerKey);
        else HIDDEN_BY_OVERLAY.put(layerKey, hidden);
        rebuildActiveHidden();
    }

    private static float parseFloatVar(@Nullable String raw, float fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            float v = Float.parseFloat(raw.trim());
            return Float.isFinite(v) ? v : fallback;
        } catch (NumberFormatException ignored) { return fallback; }
    }

    private final @NonNull String guiId;
    private final @NonNull String sessionId;
    private final @NonNull String overlayType;
    private final @NonNull Evaluator<String> guiTitle;
    private final @NonNull Evaluator<Integer> guiWidth;
    private final @NonNull Evaluator<Integer> guiHeight;
    private final @NonNull Evaluator<Integer> background;
    private final @NonNull Map<String, GuiComponent> components = new LinkedHashMap<>();
    private final @NonNull Map<String, String> variables = new LinkedHashMap<>();
    private final @NonNull Map<String, GuiSlotData> slotStates = new LinkedHashMap<>();
    private final @NonNull Map<String, String> clientVariables = new LinkedHashMap<>();
    private final @NonNull Map<String, Object> sections = new LinkedHashMap<>();
    private final @NonNull Map<String, Object> evaluatorGlobal = new LinkedHashMap<>();
    private final @NonNull Map<String, Boolean> checkedComponents = new LinkedHashMap<>();
    private final @NonNull Map<String, GuiComponentTransform> componentTransforms = new LinkedHashMap<>();
    private final @NonNull Map<String, Integer> scrollOffsets = new LinkedHashMap<>();
    private final @NonNull Set<String> hiddenComponents = new LinkedHashSet<>();
    private final @NonNull List<String> clientEvents = new ArrayList<>();
    private final @NonNull MediaManager media;
    private final @NonNull GuiRefreshController refresh;
    private final @NonNull UiMotionEngine motionEngine;
    private @Nullable UiStageScaler hudScaler;
    private boolean opened;
    private final @NonNull ActionManager actions;
    private boolean triedSurface;
    private boolean disposed;
    private @Nullable HudSurface surface;

    private boolean canInteract() {
        var mc = Minecraft.getInstance();
        return opened && !disposed && surface != null && "hud".equals(overlayType)
                && !sessionId.isEmpty() && renderable && !isExpired()
                && NeigeEngineMod.getOVERLAYS().isCurrent(this)
                && mc.player != null && mc.player.connection != null && mc.gui.screen() != null
                && !mc.gui.hud.isHidden();
    }

    /** Forward input from an explicitly opted-in screen. No raw input capture. */
    public boolean surfacePointer(double x, double y, int button) {
        return (button == 0 || button == 1) && Double.isFinite(x) && Double.isFinite(y)
                && canInteract() && surface.pointer(x, y, button);
    }

    public boolean surfaceScroll(double x, double y, double amount) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(amount)
                && canInteract() && surface.scroll(x, y, amount);
    }

    /** Authoritative routing stays with the current overlay instance on the server. */
    public boolean activateHudComponent(@NonNull String id, boolean right) {
        if (!canInteract()) return false;
        GuiComponent part = components.get(id);
        String action = right ? "right" : "click";
        if (part == null || "slot".equals(part.type()) || !part.serverActionEnabled(action)) return false;
        var data = new NbtCompound().putString("component", id)
                .putString("action", action).putString("value", "").putString("session", sessionId);
        return NeigeEngineMod.queueClientAction(new GuiActionPayload("action", guiId, NbtCodec.encode(data)),
                guiId, id, action, sessionId);
    }

    public @Nullable Identifier surfaceGif(@NonNull String id) {
        return surfaceGif(id, false);
    }

    /** Opt into bounded streaming only on clients with that decoder installed. */
    public @Nullable Identifier surfaceGif(@NonNull String id, boolean stream) {
        if (disposed || surface == null) return null;
        GuiComponent part = components.get(id);
        if (part == null || !"gif".equals(part.type())) return null;
        return media.texture(id, stream ? "stream-gif" : "gif", part.path(this), part.loop(this), part.autoplay(this));
    }

    public int surfaceMediaFrame(@NonNull String id) {
        return disposed || surface == null ? -1 : media.frameIndex(id);
    }

    private final @NonNull List<Action> openActions;
    private final @NonNull List<Action> closeActions;
    private final @NonNull Runnable closeHandler;
    private final int hudX;
    private final int hudY;
    private final boolean centered;
    private final int entityId;
    private final double worldX;
    private final double worldY;
    private final double worldZ;
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;
    private final long durationTicks;
    private final boolean distanceScale;
    private final double scaleReferenceDistance;
    private final double scaleMinDistance;
    private final boolean throughWorld;
    private final @NonNull String binding;
    private final @NonNull String offsetMode;
    private final @NonNull String orientation;
    private final double fixedYaw;
    private final double fixedPitch;
    private long ticks;
    private long lastUpdateSequence = -1L;
    private int originX;
    private int originY;
    private float projectedX;
    private float projectedY;
    private float projectedZ;
    private double distance;
    private float renderScale = 1.0F;
    private boolean projectionComputed;
    private boolean occluded;
    private boolean renderable;

    public OverlayInstance(@NonNull String overlayType, @NonNull GuiData data,
                           @NonNull ActionManager actions, @NonNull Runnable closeHandler) {
        this(overlayType, data, actions, closeHandler, null);
    }

    OverlayInstance(@NonNull String overlayType, @NonNull GuiData data, @NonNull ActionManager actions,
                    @NonNull Runnable closeHandler, @Nullable GuiOverlayData placement) {
        this.overlayType = overlayType;
        this.actions = actions;
        openActions = actions.compileObjects(data.getClientActions().getOrDefault("open", List.of()));
        closeActions = actions.compileObjects(data.getClientActions().getOrDefault("close", List.of()));
        this.closeHandler = closeHandler;
        val runtime = actions.runtime();
        guiId = data.id();
        sessionId = data.sessionId();
        guiTitle = EvaluatorFactory.create(runtime, String.class, data.title());
        guiWidth = EvaluatorFactory.create(runtime, Integer.class, data.width());
        guiHeight = EvaluatorFactory.create(runtime, Integer.class, data.height());
        background = EvaluatorFactory.create(runtime, Integer.class, data.background());
        refresh = new GuiRefreshController(data.refresh());
        media = new MediaManager(Minecraft.getInstance().getResourceManager(),
            Minecraft.getInstance().getTextureManager(), this::recordClientEvent);
        variables.putAll(data.variables());
        slotStates.putAll(data.slotStates());
        sections.putAll(data.sections());
        motionEngine = new UiMotionEngine(sectionMap("ui-motion"));
        centered = placement != null;
        val overlay = placement != null ? placement : data.overlay() == null
            ? new GuiOverlayData(overlayType, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, false, 1, 5, true)
            : data.overlay();
        hudX = overlay.hudX();
        hudY = overlay.hudY();
        entityId = overlay.entityId();
        worldX = overlay.worldX();
        worldY = overlay.worldY();
        worldZ = overlay.worldZ();
        offsetX = overlay.offsetX();
        offsetY = overlay.offsetY();
        offsetZ = overlay.offsetZ();
        durationTicks = Math.max(0L, overlay.durationTicks());
        distanceScale = overlay.distanceScale();
        scaleReferenceDistance = overlay.scaleReferenceDistance();
        scaleMinDistance = Math.max(scaleReferenceDistance, overlay.scaleMinDistance());
        throughWorld = overlay.throughWorld();
        binding = overlay.binding();
        offsetMode = overlay.offsetMode();
        orientation = overlay.orientation();
        fixedYaw = overlay.fixedYaw();
        fixedPitch = overlay.fixedPitch();
        for (GuiComponentData componentData : data.components()) {
            val component = GuiComponentFactory.create(componentData, runtime, actions, sectionMap("ui-text"));
            components.put(component.id(), component);
            if (isType(component, "checkbox")) {
                checkedComponents.put(component.id(), component.checked(evaluationContext(component)));
            }
            if (isType(component, "scroll")) scrollOffsets.put(component.id(), 0);
        }
    }

    public @NonNull String overlayType() {
        return overlayType;
    }

    public @NonNull String sessionId() {
        return sessionId;
    }

    public boolean sessionMatches(@Nullable String value) {
        return value == null || value.isBlank() || value.equals(sessionId);
    }

    public boolean isExpired() {
        return durationTicks > 0 && ticks >= durationTicks;
    }

    public synchronized long ticks() {
        return ticks;
    }

    public synchronized void tick() {
        ticks++;
        refresh.tick();
    }

    void open() {
        opened = true;
        motionEngine.resetOpenClock();
        syncHiddenLayers();
        if (!openActions.isEmpty()) actions.execute(openActions, this, "", "open", "");
    }

    @Override
    public @Nullable UiStageScaler stage() { return hudScaler; }

    @Override
    public @NonNull UiMotionEngine motionEngine() {
        return motionEngine;
    }

    @Override
    public @Nullable UiSlotStyle slotStyle() {
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public @Nullable Map<String, Object> sectionMap(@NonNull String key) {
        Object value = sections.get(key);
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    public synchronized void close() {
        if (disposed) return;
        disposed = true;
        opened = false;
        if (HIDDEN_BY_OVERLAY.remove(hiddenLayerKey()) != null) rebuildActiveHidden();
        NeigeEngineMod.cancelPosts(this);
        try {
            if (!closeActions.isEmpty()) actions.execute(closeActions, this, "", "close", "");
        } finally {
            try {
                if (surface != null) surface.close();
            } finally {
                surface = null;
                media.close();
            }
        }
    }

    public synchronized void updateVariables(@NonNull NbtCompound data) {
        long sequence = data.getLong("update-sequence", -1L);
        if (sequence >= 0 && sequence <= lastUpdateSequence) return;
        if (sequence >= 0) lastUpdateSequence = sequence;
        invalidateEvaluators();
        data.values().forEach((key, value) -> {
            if (!"slots".equals(key) && !"session".equals(key) && !"update-sequence".equals(key)) {
                variables.put(key, value.asString(""));
            }
        });
        syncHiddenLayers();
        NbtCompound slots = data.getCompound("slots");
        if (slots != null) {
            slots.values().forEach((key, value) -> {
                if (value.type() == pers.neige.engine.common.nbt.NbtTag.Type.COMPOUND) {
                    slotStates.put(key, GuiSlotData.fromNbt((NbtCompound) value.value()));
                }
            });
        }
    }

    public synchronized void render(@NonNull GuiGraphicsExtractor graphics, float partialTick) {
        if (disposed) return;
        refresh.frame();
        motionEngine.tickFrame(System.nanoTime(), "", this::resolveClientValue);
        if ("world".equals(overlayType) && !resolveWorldOrigin(graphics, partialTick)) {
            renderable = false;
            return;
        }
        hudScaler = null;
        if ("hud".equals(overlayType)) {
            String anchor = resolveClientValue("ne-hud-anchor").trim();
            String scaleSpec = resolveClientValue("ne-hud-scale").trim();
            if (!anchor.isEmpty() || !scaleSpec.isEmpty()) {
                float offsetX = parseFloatVar(resolveClientValue("ne-hud-offset-x"), 0.0F);
                float offsetY = parseFloatVar(resolveClientValue("ne-hud-offset-y"), 0.0F);
                hudScaler = UiStageScaler.anchor(anchor, scaleSpec, guiWidth(), guiHeight(), offsetX, offsetY);
                originX = 0;
                originY = 0;
                renderScale = hudScaler.logicalScale();
            } else {
                originX = hudX + (centered ? (graphics.guiWidth() - guiWidth()) / 2 : 0);
                originY = hudY;
                renderScale = 1.0F;
            }
            distance = 0.0D;
            occluded = false;
        }
        renderable = true;
        if (!triedSurface && "hud".equals(overlayType) && !sessionId.isEmpty()) {
            triedSurface = true;
            try {
                surface = HudSurfaces.open(this);
            } catch (RuntimeException failure) {
                System.getLogger(OverlayInstance.class.getName()).log(System.Logger.Level.WARNING,
                    "HUD surface rejected, using the declared layout", failure);
            }
        }
        graphics.pose().pushMatrix();
        try {
            if (surface != null) {
                surface.drawHud(graphics, partialTick);
                return;
            }
            if (hudScaler != null) {
                hudScaler.apply(graphics);
            } else if (renderScale != 1.0F) {
                graphics.pose().translate(originX, originY);
                graphics.pose().scale(renderScale, renderScale);
                graphics.pose().translate(-originX, -originY);
            }
            if ("fixed".equals(orientation)) {
                float rotation = (float) Math.toRadians(fixedYaw
                    - Minecraft.getInstance().gameRenderer.mainCamera().yRot());
                if (Math.abs(rotation) > 0.0001F) {
                    float centerX = originX + guiWidth() * 0.5F;
                    float centerY = originY + guiHeight() * 0.5F;
                    graphics.pose().translate(centerX, centerY);
                    graphics.pose().rotate(rotation);
                    graphics.pose().translate(-centerX, -centerY);
                }
            }
            drawColor(graphics, new GuiBounds(originX, originY, guiWidth(), guiHeight()),
                background(), background());
            for (GuiComponent component : components.values()) {
                if (component.parent().isEmpty()) renderComponent(graphics, component);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private boolean resolveWorldOrigin(@NonNull GuiGraphicsExtractor graphics, float partialTick) {
        val minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return false;
        projectionComputed = false;
        occluded = false;
        var position = new Vec3(worldX, worldY, worldZ);
        @Nullable Entity targetEntity = null;
        if ("entity".equals(binding) && entityId >= 0) {
            targetEntity = minecraft.level.getEntity(entityId);
            if (targetEntity == null) return false;
            position = targetEntity.getPosition(partialTick);
            if (centered) position = position.add(0, targetEntity.getBbHeight(), 0);
        }
        if ("relative".equals(offsetMode)) {
            val forward = targetEntity == null
                ? minecraft.player == null ? new Vec3(0, 0, 1) : minecraft.player.getViewVector(partialTick)
                : targetEntity.getViewVector(partialTick);
            val up = new Vec3(0, 1, 0);
            var left = forward.cross(up);
            if (left.lengthSqr() > 0.0001D) left = left.normalize();
            position = position.add(left.scale(offsetX)).add(up.scale(offsetY)).add(forward.scale(offsetZ));
        } else {
            position = position.add(offsetX, offsetY, offsetZ);
        }
        val cameraPosition = minecraft.gameRenderer.mainCamera().position();
        distance = cameraPosition.distanceTo(position);
        renderScale = calculateRenderScale(distance);
        val projected = minecraft.gameRenderer.projectPointToScreen(position);
        val point = projected.toVector3f();
        projectedX = point.x();
        projectedY = point.y();
        projectedZ = point.z();
        projectionComputed = true;
        if (!Float.isFinite(point.x()) || !Float.isFinite(point.y()) || !Float.isFinite(point.z())
            || point.z() < 0.0F || point.z() > 1.0F) return false;
        if (!throughWorld && isOccluded(minecraft, cameraPosition, position, targetEntity)) {
            occluded = true;
            return false;
        }
        originX = Math.round((point.x() + 1.0F) * graphics.guiWidth() * 0.5F);
        originY = Math.round((1.0F - point.y()) * graphics.guiHeight() * 0.5F);
        int width = scaledSize(guiWidth());
        int height = scaledSize(guiHeight());
        if (centered) {
            originX -= width / 2;
            originY -= height;
        }
        return originX >= -width && originX <= graphics.guiWidth()
            && originY >= -height && originY <= graphics.guiHeight();
    }

    private boolean isOccluded(@NonNull Minecraft minecraft, @NonNull Vec3 cameraPosition,
                               @NonNull Vec3 targetPosition, @Nullable Entity targetEntity) {
        double targetDistance = cameraPosition.distanceTo(targetPosition);
        if (targetDistance <= 0.001D) return false;
        val block = minecraft.level.clip(new ClipContext(cameraPosition, targetPosition,
            ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        if (block.getType() != HitResult.Type.MISS
            && block.getLocation().distanceTo(cameraPosition) + 0.05D < targetDistance) {
            return true;
        }
        val search = new AABB(cameraPosition, targetPosition).inflate(0.5D);
        for (Entity blocker : minecraft.level.getEntities(minecraft.player, search,
            entity -> entity != targetEntity && entity.isPickable())) {
            val hit = blocker.getBoundingBox().clip(cameraPosition, targetPosition);
            if (hit.isPresent() && hit.get().distanceTo(cameraPosition) + 0.05D < targetDistance) {
                return true;
            }
        }
        return false;
    }

    private void renderComponent(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component) {
        if (!isComponentVisible(component.id())) return;
        val bounds = bounds(component);
        val transform = componentTransform(component.id());
        if (transform.alpha() <= 0.004F) return;
        val pose = graphics.pose();
        pose.pushMatrix();
        try {
            val centerX = bounds.x() + bounds.width() / 2.0F;
            val centerY = bounds.y() + bounds.height() / 2.0F;
            pose.translate(transform.x(), transform.y());
            pose.translate(centerX, centerY);
            pose.rotate((float) Math.toRadians(transform.rotation()));
            pose.scale(transform.scaleX(), transform.scaleY());
            pose.translate(-centerX, -centerY);
            component.render(this, graphics, bounds, -1, -1);
            val children = childrenOf(component.id());
            if (isType(component, "scroll")) {
                // Both graphics adapters already apply the current pose to the clip rectangle.
                graphics.enableScissor(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height());
                try {
                    for (GuiComponent child : children) renderComponent(graphics, child);
                } finally {
                    graphics.disableScissor();
                }
            } else {
                for (GuiComponent child : children) renderComponent(graphics, child);
            }
        } finally {
            pose.popMatrix();
        }
    }

    @Override
    public @NonNull String guiId() { return guiId; }

    @Override
    public @NonNull ScriptRuntime evaluatorRuntime() { return actions.runtime(); }

    @Override
    public @NonNull Map<String, Object> evaluatorVariables() {
        val result = new LinkedHashMap<String, Object>();
        result.putAll(variables);
        result.putAll(clientVariables);
        return result;
    }

    @Override
    public @NonNull Map<String, Object> evaluatorGlobal() { return evaluatorGlobal; }

    @Override
    public @NonNull Map<String, Object> evaluatorSections() { return sections; }

    @Override
    public @NonNull Map<String, Object> evaluatorSectionCache() { return refresh.sectionCache(); }

    @Override
    public @Nullable Object componentValue(@NonNull String componentId, @NonNull String key) {
        return componentValue(componentId, key, null);
    }

    @Override
    public @Nullable String componentValue(@NonNull String componentId, @Nullable String rawKey,
                                           @Nullable String argument) {
        val component = components.get(componentId);
        if (component == null || rawKey == null || rawKey.isBlank()) return null;
        val key = normalize(rawKey);
        return switch (key) {
            case "id", "key" -> component.id();
            case "parent", "parent-key" -> component.parent();
            case "type" -> component.type();
            case "x", "local-x" -> Integer.toString(component.x(this));
            case "y", "local-y" -> Integer.toString(component.y(this));
            case "width" -> Integer.toString(component.width(this));
            case "height" -> Integer.toString(component.height(this));
            case "screen-x", "absolute-x" -> Integer.toString(bounds(component).x());
            case "screen-y", "absolute-y" -> Integer.toString(bounds(component).y());
            case "text", "value" -> component.text(this);
            case "color" -> Integer.toString(component.color(this));
            case "path" -> component.path(this);
            case "item" -> component.item(this);
            case "count" -> Integer.toString(component.count(this));
            case "checked" -> Boolean.toString(isChecked(component.id()));
            case "visible" -> Boolean.toString(isComponentVisible(component.id()));
            case "media-status" -> media.status(component.id());
            case "media-frame" -> Integer.toString(media.frameIndex(component.id()));
            case "child-count" -> Integer.toString(childrenOf(component.id()).size());
            case "children", "child-keys" -> childrenOf(component.id()).stream()
                .map(GuiComponent::id).collect(java.util.stream.Collectors.joining(","));
            default -> null;
        };
    }

    @Override
    public @Nullable String guiValue(@Nullable String rawKey, @Nullable String argument) {
        if (rawKey == null || rawKey.isBlank()) return null;
        return switch (normalize(rawKey)) {
            case "id", "gui-id", "name" -> guiId;
            case "type", "overlay-type" -> overlayType;
            case "title" -> cachedValue("gui:title", () -> guiTitle.getOrDefault(evaluationContext(null), guiId));
            case "width" -> Integer.toString(guiWidth());
            case "height" -> Integer.toString(guiHeight());
            case "active", "open" -> Boolean.toString(true);
            case "renderable" -> Boolean.toString(renderable);
            case "layer" -> "world".equals(overlayType) ? "world" : "hud";
            case "distance-scale", "distance-scaling" -> Boolean.toString(distanceScale);
            case "distance-scale-reference-distance" -> Double.toString(scaleReferenceDistance);
            case "distance-scale-min-distance" -> Double.toString(scaleMinDistance);
            case "distance" -> Double.toString(distance);
            case "scale" -> Float.toString(renderScale);
            case "through-world", "through-wall" -> Boolean.toString(throughWorld);
            case "binding" -> binding;
            case "offset-mode" -> offsetMode;
            case "orientation" -> orientation;
            case "fixed-yaw" -> Double.toString(fixedYaw);
            case "fixed-pitch" -> Double.toString(fixedPitch);
            case "occluded" -> Boolean.toString(occluded);
            case "ticks" -> Long.toString(ticks);
            case "entity-id" -> Integer.toString(entityId);
            case "component-count" -> Integer.toString(components.size());
            case "variable" -> argument == null ? null : resolveClientValue(argument);
            case "client-variable" -> argument == null ? null : clientVariables.get(argument);
            default -> null;
        };
    }

    @Override
    public @NonNull Map<String, String> clientVariablesSnapshot() { return new LinkedHashMap<>(clientVariables); }

    @Override
    public void setClientVariable(@NonNull String key, @NonNull String value) {
        clientVariables.put(key, value);
        if ("ne-hud-hide".equals(key)) syncHiddenLayers();
        invalidateEvaluators();
    }

    @Override
    public void invalidateEvaluators() {
        refresh.invalidate();
        refresh.sectionCache().clear();
    }

    @Override
    public @NonNull String resolveClientValue(@NonNull String key) {
        val value = clientVariables.get(key);
        return value == null ? variables.getOrDefault(key, "") : value;
    }

    @Override
    public void setComponentVisible(@NonNull String componentId, boolean visible) {
        if (visible) hiddenComponents.remove(componentId);
        else hiddenComponents.add(componentId);
    }

    @Override
    public boolean isComponentVisible(@NonNull String componentId) {
        if (hiddenComponents.contains(componentId) || motionEngine.isHiddenByMotion(componentId)) return false;
        val component = components.get(componentId);
        if (component == null || component.parent().isEmpty()) return true;
        return isComponentVisible(component.parent());
    }

    @Override
    public boolean isChecked(@NonNull String componentId) { return checkedComponents.getOrDefault(componentId, false); }

    @Override
    public void setChecked(@NonNull String componentId, boolean checked) { checkedComponents.put(componentId, checked); }

    @Override
    public void setComponentTranslation(@NonNull String componentId, float x, float y) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withTranslation(x, y));
        invalidateEvaluators();
    }

    @Override
    public void setComponentScale(@NonNull String componentId, float x, float y) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withScale(x, y));
        invalidateEvaluators();
    }

    @Override
    public void setComponentRotation(@NonNull String componentId, float degrees) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withRotation(degrees));
        invalidateEvaluators();
    }

    @Override
    public void setComponentAlpha(@NonNull String componentId, float alpha) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withAlpha(alpha));
        invalidateEvaluators();
    }

    @Override
    public void resetComponentTransform(@NonNull String componentId) {
        componentTransforms.remove(componentId);
        invalidateEvaluators();
    }

    @Override
    public @NonNull GuiComponentTransform componentTransform(@NonNull String componentId) {
        return motionEngine.applyTransform(componentId,
            componentTransforms.getOrDefault(componentId, GuiComponentTransform.DEFAULT));
    }

    @Override
    public void recordClientEvent(@NonNull String event) {
        if (clientEvents.size() >= 100) clientEvents.remove(0);
        clientEvents.add(event);
    }

    @Override
    public void closeLocally() { closeHandler.run(); }

    @Override
    public @Nullable String originalValue(@NonNull String key, @Nullable String argument) { return null; }

    @Override
    public <T> @Nullable T cachedValue(@NonNull String key, @NonNull java.util.function.Supplier<T> supplier) {
        return refresh.cached(key, supplier);
    }

    @Override
    public <T> @Nullable T cachedValue(@NonNull GuiComponent component, @NonNull String key,
                                       @NonNull java.util.function.Supplier<T> supplier) {
        return refresh.cached(component.id(), component.refresh(), key, supplier);
    }

    @Override
    public @NonNull EvaluationContext evaluationContext(@Nullable GuiComponent component) {
        return new EvaluationContext(this, component == null ? "" : component.id(), "", "");
    }

    @Override
    public @NonNull GuiBounds bounds(@NonNull GuiComponent component) {
        var x = originX + component.x(this);
        var y = originY + component.y(this);
        var parent = components.get(component.parent());
        while (parent != null) {
            x += parent.x(this);
            y += parent.y(this);
            if (isType(parent, "scroll")) y -= scrollOffsets.getOrDefault(parent.id(), 0);
            parent = components.get(parent.parent());
        }
        return new GuiBounds(x, y, component.width(this), component.height(this));
    }

    @Override
    public boolean isHovered(@NonNull GuiComponent component, int mouseX, int mouseY) { return false; }

    @Override
    public int maximumScroll(@NonNull GuiComponent scroll) {
        return Math.max(0, contentBottom(scroll) - Math.max(0, scroll.height(this)));
    }

    @Override
    public @NonNull String currentFrame(@NonNull GuiComponent component) {
        val frames = component.frames(this);
        if (frames.isEmpty()) return component.path(this);
        int period = Math.max(1, component.hz(this) / 50);
        return frames.get((int) ((ticks / period) % frames.size()));
    }

    @Override
    public @NonNull Font fontRenderer() { return Minecraft.getInstance().font; }

    @Override
    public @NonNull List<GuiComponent> childrenOf(@NonNull String parentId) {
        val result = new ArrayList<GuiComponent>();
        for (val component : components.values()) {
            if (parentId.equals(component.parent())) result.add(component);
        }
        return result;
    }

    @Override
    public void drawColor(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds, int color, int endColor) {
        if (color == endColor) graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), color);
        else graphics.fillGradient(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), color, endColor);
    }

    @Override
    public int applyAlpha(@NonNull GuiComponent component, int color) {
        int sourceAlpha = color >>> 24;
        if (sourceAlpha == 0) sourceAlpha = 255;
        int alpha = Math.round(sourceAlpha * componentTransform(component.id()).alpha());
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    public void drawTexture(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                            @NonNull GuiBounds bounds, @NonNull String path) {
        if (path != null && path.startsWith("ring:")) {
            drawProceduralRing(graphics, component, bounds, path);
            return;
        }
        val texture = texture(path);
        if (texture == null) {
            drawColor(graphics, bounds, applyAlpha(component, component.color(this)),
                applyAlpha(component, component.endColor(this)));
            return;
        }
        try {
            UiTextureSpec.drawConfiguredTexture(graphics, this, component.id(), texture, bounds,
                componentTransform(component.id()).alpha());
        } catch (Throwable error) {
            recordClientEvent("overlay-texture-error:" + component.id());
            drawColor(graphics, bounds, applyAlpha(component, component.color(this)),
                applyAlpha(component, component.endColor(this)));
        }
    }

    private void drawProceduralRing(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                                    @NonNull GuiBounds bounds, @NonNull String spec) {
        String[] parts = spec.split(":", 3);
        String style = parts.length > 1 ? parts[1] : "norm";
        double ratio = parts.length > 2 ? UiTextureSpec.resolveScalar(this, parts[2], 0.0F) : 0.0;
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        float alpha = componentTransform(component.id()).alpha();
        Map<String, Object> texCfg = sectionMap("ui-texture");
        if (texCfg != null && texCfg.get(component.id()) instanceof Map<?, ?> cfgMap) {
            alpha *= UiTextureSpec.resolveScalar(this, cfgMap.get("alpha"), 1.0F);
        }
        alpha = Math.max(0.0F, Math.min(1.0F, alpha));
        if (alpha <= 0.004F) return;
        int fgColor = switch (style) {
            case "cyan" -> 0xF07CE0F5;
            case "warn" -> 0xF5E54865;
            case "dim" -> 0x458AA0AC;
            default -> 0xF0EAF4F8;
        };
        int trackColor = "dim".equals(style) ? 0x22FFFFFF : 0x33FFFFFF;
        fgColor = multiplyAlpha(fgColor, alpha);
        trackColor = multiplyAlpha(trackColor, alpha);
        float cx = bounds.x() + bounds.width() * 0.5F;
        float cy = bounds.y() + bounds.height() * 0.5F;
        float outerR = Math.min(bounds.width(), bounds.height()) * 0.5F - 0.4F;
        float innerR = Math.max(1.0F, outerR - 1.7F);
        if (outerR <= innerR) return;
        UiDraw.ring(graphics, cx, cy, innerR, outerR, 1.0, trackColor);
        if (ratio > 0.005) UiDraw.ring(graphics, cx, cy, innerR, outerR, ratio, fgColor);
    }

    private static int multiplyAlpha(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
        return (argb & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    @Override
    public void drawMedia(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                          @NonNull GuiBounds bounds) {
        val texture = media.texture(component.id(), component.type(), component.path(this),
            component.loop(this), component.autoplay(this));
        if (texture == null) {
            drawColor(graphics, bounds, applyAlpha(component, component.color(this)),
                applyAlpha(component, component.endColor(this)));
            return;
        }
        UiTextureSpec.drawConfiguredTexture(graphics, this, component.id(), texture, bounds,
            componentTransform(component.id()).alpha());
    }

    @Override
    public void drawItem(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                         @NonNull String item, int count) {
        try {
            var value = BuiltInRegistries.ITEM.getValue(Identifier.parse(item));
            if (value == null) return;
            ItemStack stack = new ItemStack(value, Math.max(1, count));
            int x = bounds.x() + Math.max(0, (bounds.width() - 16) / 2);
            int y = bounds.y() + Math.max(0, (bounds.height() - 16) / 2);
            graphics.item(stack, x, y);
            graphics.itemDecorations(fontRenderer(), stack, x, y);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public @NonNull String slotItem(@NonNull GuiComponent component) {
        GuiSlotData state = slotStates.get(component.id());
        if (state == null && !component.identifier(this).isBlank()) {
            state = slotStates.get(component.identifier(this));
        }
        return state == null ? component.item(this) : state.item();
    }

    @Override
    public int slotCount(@NonNull GuiComponent component) {
        GuiSlotData state = slotStates.get(component.id());
        if (state == null && !component.identifier(this).isBlank()) {
            state = slotStates.get(component.identifier(this));
        }
        return state == null ? component.count(this) : state.count();
    }

    @Override
    public void drawScrollBar(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                              @NonNull GuiBounds bounds) {
        int maximum = maximumScroll(component);
        if (maximum <= 0 || bounds.width() < 6) return;
        int barHeight = Math.max(8, bounds.height() * bounds.height() / (bounds.height() + maximum));
        int barY = bounds.y() + (bounds.height() - barHeight) * scrollOffsets.getOrDefault(component.id(), 0) / maximum;
        graphics.fill(bounds.x() + bounds.width() - 4, barY, bounds.x() + bounds.width() - 1, barY + barHeight, 0xFFB0B0B0);
    }

    public synchronized @NonNull String stateJson() {
        StringBuilder result = new StringBuilder("{\"active\":true,\"type\":\"")
            .append(escape(overlayType)).append("\",\"gui\":\"").append(escape(guiId))
            .append("\",\"renderable\":").append(renderable)
            .append(",\"layer\":\"").append("world".equals(overlayType) ? "world" : "hud").append('"')
            .append(",\"distance-scale\":").append(distanceScale)
            .append(",\"distance-scale-reference-distance\":").append(scaleReferenceDistance)
            .append(",\"distance-scale-min-distance\":").append(scaleMinDistance)
            .append(",\"distance\":").append(distance)
            .append(",\"scale\":").append(renderScale)
            .append(",\"through-world\":").append(throughWorld)
            .append(",\"binding\":\"").append(escape(binding)).append("\",\"offset-mode\":\"")
            .append(escape(offsetMode)).append("\",\"orientation\":\"").append(escape(orientation))
            .append("\",\"fixed-yaw\":").append(fixedYaw).append(",\"fixed-pitch\":").append(fixedPitch)
            .append(",\"world-x\":").append(worldX).append(",\"world-y\":").append(worldY)
            .append(",\"world-z\":").append(worldZ).append(",\"offset-x\":").append(offsetX)
            .append(",\"offset-y\":").append(offsetY).append(",\"offset-z\":").append(offsetZ)
            .append(",\"occluded\":").append(occluded)
            .append(",\"projection\":{")
            .append("\"computed\":").append(projectionComputed)
            .append(",\"x\":").append(projectedX)
            .append(",\"y\":").append(projectedY)
            .append(",\"z\":").append(projectedZ).append('}')
            .append(",\"entity-id\":").append(entityId)
            .append(",\"ticks\":").append(ticks)
            .append(",\"client-events\":").append(listJson(clientEvents)).append(",\"components\":[");
        int index = 0;
        for (GuiComponent component : components.values()) {
            if (index++ > 0) result.append(',');
            result.append("{\"id\":\"").append(escape(component.id())).append("\",\"type\":\"")
                .append(escape(component.type())).append("\",\"implementation\":\"")
                .append(escape(component.getClass().getName())).append("\",\"visible\":")
                .append(isComponentVisible(component.id())).append(",\"x\":").append(component.x(this))
                .append(",\"y\":").append(component.y(this)).append(",\"text\":\"")
                .append(escape(component.text(this))).append("\",\"width\":")
                .append(component.width(this)).append(",\"height\":").append(component.height(this));
            component.appendTextState(result);
            if ("slot".equalsIgnoreCase(component.type())) {
                result.append(",\"identifier\":\"").append(escape(component.identifier(this)))
                    .append("\",\"mapped-item\":\"").append(escape(slotItem(component)))
                    .append("\",\"mapped-count\":").append(slotCount(component));
            }
            if (isMedia(component)) result.append(",\"media-status\":\"")
                .append(escape(media.status(component.id()))).append("\",\"media-frame\":")
                .append(media.frameIndex(component.id()));
            result.append('}');
        }
        return result.append("]}").toString();
    }

    private int contentBottom(@NonNull GuiComponent parent) {
        int bottom = 0;
        for (GuiComponent child : childrenOf(parent.id())) {
            bottom = Math.max(bottom, child.y(this) + child.height(this));
            bottom = Math.max(bottom, child.y(this) + contentBottom(child));
        }
        return bottom;
    }

    private int guiWidth() {
        return Math.max(1, cachedValue("gui:width", () -> guiWidth.getOrDefault(evaluationContext(null), 320)));
    }

    private int guiHeight() {
        return Math.max(1, cachedValue("gui:height", () -> guiHeight.getOrDefault(evaluationContext(null), 180)));
    }

    private int scaledSize(int value) {
        return Math.max(1, Math.round(value * renderScale));
    }

    private float calculateRenderScale(double targetDistance) {
        if (!distanceScale) return 1.0F;
        double naturalScale = scaleReferenceDistance / Math.max(scaleReferenceDistance, targetDistance);
        double minimumScale = scaleReferenceDistance / scaleMinDistance;
        return (float) Math.max(minimumScale, Math.min(1.0D, naturalScale));
    }

    private int background() {
        return cachedValue("gui:background", () -> background.getOrDefault(evaluationContext(null), 0));
    }

    private static @NonNull String normalize(@NonNull String value) {
        return value.trim().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }

    private static boolean isType(@Nullable GuiComponent component, @NonNull String type) {
        return component != null && type.equalsIgnoreCase(component.type());
    }

    private static boolean isMedia(@Nullable GuiComponent component) {
        if (component == null) return false;
        String type = component.type().toLowerCase(java.util.Locale.ROOT);
        return type.equals("gif") || type.equals("animated-gif") || type.equals("video") || type.equals("mp4");
    }

    private static @Nullable Identifier texture(@Nullable String path) {
        if (path == null || path.isBlank() || path.startsWith("url<->") || path.startsWith("base64<->")) return null;
        String value = path.startsWith("local<->") ? path.substring("local<->".length()) : path;
        if (value.startsWith("/")) value = value.substring(1);
        return value.contains(":") ? Identifier.tryParse(value) : Identifier.tryBuild("neigeengine", value);
    }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static @NonNull String listJson(@NonNull Iterable<String> values) {
        val result = new StringBuilder("[");
        int index = 0;
        for (String value : values) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(value)).append('"');
        }
        return result.append(']').toString();
    }
}
