package pers.neige.engine.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.client.network.GuiPayload;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.gui.GuiRefreshData;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.ItemNodeQuery;
import pers.neige.engine.item.ItemComponentView;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.gui.component.GuiComponentFactory;
import pers.neige.engine.client.gui.component.UiSlotStyle;
import pers.neige.engine.client.gui.component.WidgetFont;
import pers.neige.engine.client.gui.component.impl.InputComponent;
import pers.neige.engine.client.gui.component.impl.ItemComponent;
import pers.neige.engine.client.gui.motion.UiMotionEngine;
import pers.neige.engine.client.gui.render.UiRenderContext;
import pers.neige.engine.client.gui.render.UiStageScaler;
import pers.neige.engine.client.gui.render.UiTextureSpec;
import pers.neige.engine.client.gui.sound.ClientUiSound;
import pers.neige.engine.client.media.MediaManager;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/**
 * GUI session coordinator. Component parsing and rendering live in the
 * {@code gui.component} package; this class owns only session state, layout,
 * input dispatch and the server/client protocol.
 */
@Getter
public final class GuiScreen extends Screen implements GuiComponentContext, UiRenderContext {
    private static final @NonNull AtomicInteger CREATED = new AtomicInteger();
    private static final @NonNull AtomicInteger CLOSED = new AtomicInteger();
    private static final @NonNull AtomicInteger REMOVED = new AtomicInteger();
    private static final @NonNull Deque<String> LIFECYCLE = new ArrayDeque<>();
    private static volatile @NonNull String lastCreated = "";
    private static volatile @NonNull String lastClosed = "";
    private static volatile @NonNull String lastRemoved = "";
    private final @NonNull String guiId;
    private final @NonNull String sessionId;
    private final @NonNull Evaluator<String> guiTitle;
    private final @Nullable WidgetFont titleFont;
    private int titleWidth;
    private final @NonNull Evaluator<Integer> guiWidth;
    private final @NonNull Evaluator<Integer> guiHeight;
    private final @NonNull Evaluator<Integer> background;
    private final boolean backdrop;
    private final @NonNull String closeKey;
    private final @NonNull Map<String, GuiComponent> components = new LinkedHashMap<>();
    private final @NonNull Map<String, List<GuiComponent>> children = new LinkedHashMap<>();
    private final @NonNull Map<String, Integer> cellIndices = new LinkedHashMap<>();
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
    private final @NonNull List<Action> openActions;
    private final @NonNull List<Action> closeActions;
    private boolean opened;
    private boolean disposed;
    private final @NonNull MediaManager media;
    private final @NonNull GuiRefreshController refresh;
    private final @NonNull UiMotionEngine motionEngine;
    private final @Nullable UiSlotStyle slotStyle;
    private @Nullable OriginalScreenInfo originalScreen;
    private final @NonNull List<InputComponent> inputs = new ArrayList<>();
    @Getter(lombok.AccessLevel.NONE)
    private final EnterKeys enterKeys = new EnterKeys();
    private @NonNull String hoveredComponent = "";
    private long ticks;
    private final long startedAt = System.nanoTime();
    private long lastUpdateSequence = -1L;
    private int originX;
    private @Nullable UiStageScaler stage;
    private int originY;
    private int tooltipX;
    private int tooltipY;
    private int tooltipWidth;
    private int tooltipHeight;
    private @NonNull ItemStack tooltipStack = ItemStack.EMPTY;
    private record TooltipInput(@NonNull String item, @NonNull String name, int count, int anchorX, int anchorY,
                                int screenWidth, int screenHeight) {}
    private @Nullable TooltipInput tooltipInput;
    private int dragButton = -1;
    private final @NonNull Map<String, String> dragComponents = new LinkedHashMap<>();

    private @Nullable GuiSurface surface;
    private boolean checkedSurface;
    private final SurfaceItems surfaceItems = new SurfaceItems();
    @Getter(lombok.AccessLevel.NONE)
    private final Map<ItemComponent, PreviewArea> previews = new LinkedHashMap<>();
    @Getter(lombok.AccessLevel.NONE)
    private ItemComponent hoveredPreview;

    /** Read-only display item from a server-provided session variable (base64 gzip NBT). */
    public @NonNull ItemStack surfaceItem(@NonNull String key) {
        if (disposed || surface == null || originalScreen != null || sessionId.isEmpty()
            || Minecraft.getInstance().gui.screen() != this) return ItemStack.EMPTY;
        return surfaceItems.get(key, variables.get(key));
    }

    private @Nullable GuiSurface surface() {
        if (!checkedSurface && !disposed && originalScreen == null && !sessionId.isEmpty()) {
            checkedSurface = true;
            try {
                surface = Surfaces.open(this);
            } catch (RuntimeException failure) {
                System.getLogger(GuiScreen.class.getName()).log(System.Logger.Level.WARNING,
                    "GUI surface rejected, using the declared layout", failure);
            }
        }
        return surface;
    }

    /** Let a local surface reuse this session's declared GIF, resource revision and cleanup. */
    public @Nullable Identifier surfaceGif(@NonNull String id) {
        return surfaceGif(id, false);
    }

    /** Opt into bounded streaming only on clients with that decoder installed. */
    public @Nullable Identifier surfaceGif(@NonNull String id, boolean stream) {
        if (disposed || surface == null || Minecraft.getInstance().gui.screen() != this) return null;
        GuiComponent component = components.get(id);
        if (component == null || !"gif".equals(component.type())) return null;
        return media.texture(id, stream ? "stream-gif" : "gif", component.path(this), component.loop(this), component.autoplay(this));
    }

    /** Access only a declared video on the currently displayed surface. */
    public @Nullable Identifier surfaceVideo(@NonNull String id) {
        if (disposed || surface == null || Minecraft.getInstance().gui.screen() != this) return null;
        GuiComponent component = components.get(id);
        if (component == null || !"video".equals(component.type())) return null;
        return media.texture(id, "video", component.path(this), component.loop(this), component.autoplay(this));
    }

    public int surfaceMediaFrame(@NonNull String id) {
        return disposed || surface == null ? -1 : media.frameIndex(id);
    }

    /** Invoke only a component action declared for this live screen. */
    public boolean activateComponent(@NonNull String id, boolean right) {
        return activateComponent(id, right, "");
    }

    /** Send the value of a local surface field through the live component's declared action.
     *  The server must validate this player-provided text before using it. */
    public boolean activateComponent(@NonNull String id, boolean right, @NonNull String value) {
        if (!SurfaceText.accepts(value)) return false;
        if (disposed || surface == null || originalScreen != null || sessionId.isEmpty() || Minecraft.getInstance().gui.screen() != this)
            return false;
        GuiComponent component = components.get(id);
        String action = right ? "right" : "click";
        if (component == null || isType(component, "slot") || !component.serverActionEnabled(action)) return false;
        trigger(component, action, value);
        return true;
    }

    public GuiScreen(@NonNull GuiPayload payload) {
        this(decode(payload));
    }

    public GuiScreen(@NonNull GuiData data) {
        this(data, data.sessionId(), null);
    }

    private GuiScreen(@NonNull GuiData data, @Nullable OriginalScreenInfo originalScreen) {
        this(data, "", originalScreen);
    }

    private GuiScreen(@NonNull GuiData data, @NonNull String sessionId,
                      @Nullable OriginalScreenInfo originalScreen) {
        super(Component.literal(data.id()));
        val actions = NeigeEngineMod.actions();
        val runtime = actions.runtime();
        openActions = actions.compileObjects(data.getClientActions().getOrDefault("open", List.of()));
        closeActions = actions.compileObjects(data.getClientActions().getOrDefault("close", List.of()));
        guiId = data.id();
        this.sessionId = sessionId == null ? "" : sessionId;
        CREATED.incrementAndGet();
        lastCreated = guiId + ":" + sessionHash(this.sessionId);
        recordLifecycle("create", guiId, this.sessionId, false);
        guiTitle = EvaluatorFactory.create(runtime, String.class, data.title());
        titleFont = data.getTitleFont() == null ? null : new WidgetFont(runtime, data.getTitleFont());
        guiWidth = EvaluatorFactory.create(runtime, Integer.class, data.width());
        guiHeight = EvaluatorFactory.create(runtime, Integer.class, data.height());
        background = EvaluatorFactory.create(runtime, Integer.class, data.background());
        backdrop = data.isBackdrop();
        closeKey = data.getCloseKey();
        refresh = new GuiRefreshController(data.refresh());
        this.originalScreen = originalScreen;
        media = new MediaManager(Minecraft.getInstance().getResourceManager(),
            Minecraft.getInstance().getTextureManager(), this::recordClientEvent);
        variables.putAll(data.variables());
        slotStates.putAll(data.slotStates());
        sections.putAll(data.sections());
        motionEngine = new UiMotionEngine(sectionMap("ui-motion"));
        val slotSection = sectionMap("ui-slots");
        slotStyle = slotSection == null ? null : new UiSlotStyle(slotSection);
        for (GuiComponentData componentData : data.components()) {
            val component = GuiComponentFactory.create(componentData, runtime, actions, sectionMap("ui-text"));
            components.put(component.id(), component);
            val siblings = children.computeIfAbsent(component.parent(), ignored -> new ArrayList<>());
            cellIndices.put(component.id(), siblings.size());
            siblings.add(component);
            if (isType(component, "checkbox")) {
                checkedComponents.put(component.id(), component.checked(evaluationContext(component)));
            }
            if (isType(component, "scroll")) scrollOffsets.put(component.id(), 0);
            if (component instanceof InputComponent input) inputs.add(input);
            if (component instanceof ItemComponent item && item.preview()) previews.put(item, null);
        }
    }

    private static @NonNull GuiData decode(@NonNull GuiPayload payload) {
        final @NonNull GuiData data;
        try {
            data = GuiData.fromNbt(payload.tag());
        } catch (IOException error) {
            throw new IllegalArgumentException("Invalid GUI payload", error);
        }
        return data;
    }

    /** Creates a reusable component session for the tooltip renderer. */
    public static @NonNull GuiScreen tooltip(@NonNull GuiData data) {
        return new GuiScreen(data);
    }

    /** Creates a screen that replaces a vanilla surface while retaining a read-only snapshot of it. */
    public static @NonNull GuiScreen interfaceScreen(@NonNull GuiData data,
                                                     @Nullable OriginalScreenInfo originalScreen) {
        return new GuiScreen(data, originalScreen);
    }

    public @NonNull String guiId() {
        return guiId;
    }

    public @NonNull String sessionId() {
        return sessionId;
    }

    public boolean sessionMatches(@Nullable String value) {
        return value == null || value.isBlank() || value.equals(sessionId);
    }

    public @NonNull ScriptRuntime evaluatorRuntime() {
        return NeigeEngineMod.actions().runtime();
    }

    public @NonNull Map<String, Object> evaluatorVariables() {
        val result = new LinkedHashMap<String, Object>();
        result.putAll(variables);
        result.putAll(clientVariables);
        return result;
    }

    public @NonNull Map<String, Object> evaluatorGlobal() {
        return evaluatorGlobal;
    }

    public @NonNull Map<String, Object> evaluatorSections() {
        return sections;
    }

    public @NonNull Map<String, Object> evaluatorSectionCache() {
        return refresh.sectionCache();
    }

    public @Nullable Object componentValue(@NonNull String componentId, @NonNull String key) {
        return componentValue(componentId, key, null);
    }

    public @Nullable String guiValue(@Nullable String rawKey, @Nullable String argument) {
        if (rawKey == null || rawKey.isBlank()) return null;
        String key = normalizeInfoKey(rawKey);
        return switch (key) {
            case "id", "gui-id", "name" -> guiId;
            case "title" -> title();
            case "width" -> Integer.toString(guiWidth());
            case "height" -> Integer.toString(guiHeight());
            case "background", "background-color" -> Integer.toString(background());
            case "active", "open" -> Boolean.toString(true);
            case "refresh-mode" -> refresh.mode();
            case "refresh-tick-cooldown" -> Long.toString(refresh.tickCooldown());
            case "refresh-frame-cooldown" -> Long.toString(refresh.frameCooldown());
            case "ticks" -> Long.toString(ticks);
            case "component-count" -> Integer.toString(components.size());
            case "variable-count" -> Integer.toString(variables.size());
            case "client-variable-count" -> Integer.toString(clientVariables.size());
            case "section-count" -> Integer.toString(sections.size());
            case "hovered", "hovered-component" -> hoveredComponent;
            case "input", "input-value" -> inputValue(argument);
            case "focused-input" -> {
                val input = activeInput();
                yield input == null ? "" : input.id();
            }
            case "has-component", "contains-component" -> Boolean.toString(findComponent(argument) != null);
            case "variable" -> argument == null ? null : resolveClientValue(argument);
            case "client-variable" -> argument == null ? null : clientVariables.get(argument);
            case "server-variable" -> argument == null ? null : variables.get(argument);
            case "section" -> valueString(argument == null ? null : sections.get(argument));
            case "scroll-offset" -> argument == null ? null
                : Integer.toString(scrollOffsets.getOrDefault(resolveComponentId(argument), 0));
            case "max-scroll" -> {
                GuiComponent component = findComponent(argument);
                yield component == null ? null : Integer.toString(maximumScroll(component));
            }
            default -> null;
        };
    }

    public @Nullable String componentValue(@NonNull String componentId, @Nullable String rawKey,
                                           @Nullable String argument) {
        GuiComponent component = findComponent(componentId);
        if (component == null || rawKey == null || rawKey.isBlank()) return null;
        String key = normalizeInfoKey(rawKey);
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
            case "text", "value" -> component instanceof InputComponent input && input.getWidget() != null
                ? input.getValue() : component.text(this);
            case "length" -> component instanceof InputComponent input ? Integer.toString(input.length()) : null;
            case "remaining" -> component instanceof InputComponent input ? Integer.toString(input.remaining()) : null;
            case "color" -> Integer.toString(component.color(this));
            case "end-color", "endcolor" -> Integer.toString(component.endColor(this));
            case "hover-color", "hovercolor" -> Integer.toString(component.hoverColor(this));
            case "checked-color", "checkedcolor" -> Integer.toString(component.checkedColor(this));
            case "unchecked-color", "uncheckedcolor" -> Integer.toString(component.uncheckedColor(this));
            case "path" -> component.path(this);
            case "frames" -> String.join(",", component.frames(this));
            case "item" -> component.item(this);
            case "count" -> Integer.toString(component.count(this));
            case "identifier", "slot-identifier" -> component.identifier(this);
            case "interact", "slot-interact" -> Boolean.toString(component.interact(this));
            case "item-size", "itemsize" -> Integer.toString(component.itemSize(this));
            case "checked" -> Boolean.toString(isChecked(component.id()));
            case "group" -> component.group(this);
            case "group-uncheckable", "groupuncheckable" -> Boolean.toString(component.groupUncheckable(this));
            case "scroll-step", "scrollstep" -> Integer.toString(component.scrollStep(this));
            case "cycle" -> Integer.toString(component.cycle(this));
            case "hz" -> Integer.toString(component.hz(this));
            case "loop" -> Boolean.toString(component.loop(this));
            case "autoplay", "auto-play" -> Boolean.toString(component.autoplay(this));
            case "media-status" -> media.status(component.id());
            case "media-frame" -> Integer.toString(media.frameIndex(component.id()));
            case "visible" -> Boolean.toString(isComponentVisible(component.id()));
            case "hidden" -> Boolean.toString(hiddenComponents.contains(component.id()));
            case "interactive" -> Boolean.toString(isInteractive(component));
            case "child-count" -> Integer.toString(childrenOf(component.id()).size());
            case "children", "child-keys" -> childrenOf(component.id()).stream()
                .map(GuiComponent::id).collect(java.util.stream.Collectors.joining(","));
            case "scroll-offset" -> Integer.toString(scrollOffsets.getOrDefault(component.id(), 0));
            case "max-scroll" -> Integer.toString(maximumScroll(component));
            case "has-client-action" -> Boolean.toString(argument != null
                && component.clientActions().containsKey(argument));
            default -> null;
        };
    }

    private static @NonNull String normalizeInfoKey(@NonNull String value) {
        return value.trim().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }

    private static @Nullable String valueString(@Nullable Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private @Nullable GuiComponent findComponent(@Nullable String rawId) {
        if (rawId == null || rawId.isBlank()) return null;
        GuiComponent exact = components.get(rawId);
        if (exact != null) return exact;
        return components.get(resolveComponentId(rawId));
    }

    private @NonNull String resolveComponentId(@NonNull String rawId) {
        return rawId.replace('/', '$').replace('.', '$');
    }

    @Override
    public @NonNull EvaluationContext evaluationContext(@Nullable GuiComponent component) {
        return new EvaluationContext(this, component == null ? "" : component.id(), "", "");
    }

    private String title() {
        return cachedValue("gui:title", () -> guiTitle.getOrDefault(evaluationContext(null), guiId));
    }

    private void drawTitle(@NonNull GuiGraphicsExtractor graphics, int x, int y) {
        val renderer = titleFont == null ? clientFont() : titleFont.resolve(this, null);
        val value = title();
        graphics.text(renderer, value, x + 8, y + 4, 0xFFFFFFFF);
        if (titleFont != null) titleWidth = renderer.width(value);
    }

    private int guiWidth() {
        return Math.max(1, cachedValue("gui:width", () -> guiWidth.getOrDefault(evaluationContext(null), 320)));
    }

    public int guiHeight() {
        return Math.max(1, cachedValue("gui:height", () -> guiHeight.getOrDefault(evaluationContext(null), 180)));
    }

    private int background() {
        return cachedValue("gui:background", () -> background.getOrDefault(evaluationContext(null), 0xCC202020));
    }

    @Override
    public void resize(int width, int height) {
        val focused = activeInput();
        super.resize(width, height);
        if (focused != null && focused.getWidget() != null && focused.getWidget().active) setFocused(focused.getWidget());
    }

    private @Nullable InputComponent activeInput() {
        for (val input : inputs) if (input.focused()) return input;
        return null;
    }

    private @Nullable InputComponent defaultInput() {
        if (inputs.size() == 1) return inputs.get(0);
        return activeInput();
    }

    /** Single-editor accessors retained for existing client scripts. */
    public @Nullable EditBox getInput() {
        val input = defaultInput();
        return input != null && input.getWidget() instanceof EditBox box ? box : null;
    }

    public @Nullable GuiComponent getInputSpec() { return defaultInput(); }

    private @NonNull String inputValue(@Nullable String id) {
        val component = id == null || id.isBlank() ? defaultInput() : findComponent(id);
        return component instanceof InputComponent input ? input.getValue() : "";
    }

    @Override
    public boolean setInput(@NonNull String id, @NonNull String text) {
        if (!(findComponent(id) instanceof InputComponent input) || input.getWidget() == null) return false;
        input.setValue(text);
        invalidateEvaluators();
        return true;
    }

    private void layoutInput(@NonNull InputComponent input, @NonNull GuiBounds bounds, boolean init) {
        val previous = input.getWidget();
        val widget = input.layout(this, font, bounds, value -> {
            invalidateEvaluators();
            trigger(input, "change", value);
        });
        updateInputState(input, bounds);
        if (!init && previous == widget) return;
        val focused = previous != null && previous.isFocused();
        if (!init && previous != null) removeWidget(previous);
        addWidget(widget);
        if (focused && widget.active) setFocused(widget);
    }

    @Override
    protected void init() {
        hoveredPreview = null;
        updateStage();
        if (surface() == null) {
            if (!inputs.isEmpty()) syncEnterKeys();
            for (val input : inputs) layoutInput(input, bounds(input), true);
        }
        openOnce();
    }

    @Override
    public long animationTicks() { return (System.nanoTime() - startedAt) / 50_000_000L; }

    @Override
    public void tick() {
        ticks++;
        refresh.tick();
        // A release can go to another screen, an overlay or the OS.
        if (!inputs.isEmpty()) syncEnterKeys();
        super.tick();
    }

    private void updateStage() {
        int w = guiWidth(), h = guiHeight();
        stage = "true".equalsIgnoreCase(resolveClientValue("ne-fit-screen")) ? UiStageScaler.fit(w, h) : null;
        originX = stage == null ? (width - w) / 2 : 0;
        originY = stage == null ? (height - h) / 2 : 0;
    }

    private @NonNull MouseButtonEvent localEvent(@NonNull MouseButtonEvent event) {
        return stage == null ? event : new MouseButtonEvent(stage.toLocalX(event.x()), stage.toLocalY(event.y()), event.buttonInfo());
    }

    @Override
    public @Nullable UiStageScaler stage() { return stage; }

    @Override
    public @NonNull UiMotionEngine motionEngine() {
        return motionEngine;
    }

    @Override
    public @Nullable UiSlotStyle slotStyle() {
        return slotStyle;
    }

    @Override
    @SuppressWarnings("unchecked")
    public @Nullable Map<String, Object> sectionMap(@NonNull String key) {
        Object value = sections.get(key);
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    @Override
    public @Nullable ItemStack resolveSlotItem(@NonNull GuiComponent component) {
        val identifier = component.identifier(this);
        if (identifier.isBlank()) return null;
        val live = resolveClientSlot(identifier);
        if (live != null) return live;
        val slot = slotStates.getOrDefault(component.id(), slotStates.get(identifier));
        return slot == null ? null : slot.count() <= 0 ? ItemStack.EMPTY : itemStack(slot.item(), slot.count());
    }

    @Override
    public void extractBackground(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
        GuiSurface local = surface();
        if (backdrop && (local == null || local.drawDefaultBackground())) {
            super.extractBackground(graphics, mouseX, mouseY, tick);
        }
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                   float partialTick) {
        hoveredPreview = null;
        refresh.frame();
        motionEngine.tickFrame(System.nanoTime(), hoveredComponent, this::resolveClientValue);
        updateStage();
        GuiSurface local = surface();
        if (local != null) {
            local.draw(graphics, mouseX, mouseY, partialTick);
            return;
        }
        if (!previews.isEmpty()) beginPreviews(mouseX, mouseY);
        if (stage != null) {
            val scaler = stage;
            graphics.fill(0, 0, width, height, background());
            for (GuiComponent component : components.values()) {
                if (component.parent().isEmpty() && component.id().startsWith("bg-full-")) {
                    if (!isComponentVisible(component.id())) continue;
                    component.render(this, graphics, new GuiBounds(0, 0, width, height), mouseX, mouseY);
                }
            }
            int lx = (int) Math.floor(scaler.toLocalX(mouseX));
            int ly = (int) Math.floor(scaler.toLocalY(mouseY));
            graphics.pose().pushMatrix();
            try {
                scaler.apply(graphics);
                drawTitle(graphics, 0, 0);
                for (GuiComponent component : components.values()) {
                    if (component.parent().isEmpty() && !component.id().startsWith("bg-full-")) {
                        renderComponent(graphics, component, lx, ly);
                    }
                }
            } finally {
                graphics.pose().popMatrix();
            }
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            renderCursorAndTooltip(graphics, mouseX, mouseY, lx, ly);
            return;
        }
        graphics.fill(originX, originY, originX + guiWidth(), originY + guiHeight(), background());
        drawTitle(graphics, originX, originY);
        for (GuiComponent component : components.values()) {
            if (component.parent().isEmpty()) renderComponent(graphics, component, mouseX, mouseY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if ("transparent".equalsIgnoreCase(resolveClientValue("ne-slot-frame"))) {
            renderCursorAndTooltip(graphics, mouseX, mouseY, mouseX, mouseY);
        } else if (hoveredPreview != null) {
            renderPreviewTooltip(graphics, mouseX, mouseY);
        }
    }

    private PreviewArea previewArea(ItemComponent item) {
        if (!isComponentVisible(item.id())) return null;
        var area = PreviewArea.of(bounds(item));
        for (GuiComponent part = item; part != null; part = components.get(part.parent())) {
            if (componentTransform(part.id()).alpha() <= 0.004F) return null;
            if (isType(part, "scroll")) area = area.clip(bounds(part));
        }
        return area.left() < area.right() && area.top() < area.bottom() ? area : null;
    }

    private void beginPreviews(int x, int y) {
        double lx = stage == null ? x : stage.toLocalX(x);
        double ly = stage == null ? y : stage.toLocalY(y);
        var hit = PreviewArea.hover(reverseComponents(), part -> isComponentVisibleAt(part, lx, ly)
            && (!(part instanceof ItemComponent item) || !item.preview() || previewArea(item) != null),
            previews::containsKey, part -> isInteractive(part) || readOnlySlot(part));
        hoveredPreview = hit instanceof ItemComponent item ? item : null;
        int index = 0;
        for (var entry : previews.entrySet()) {
            var item = entry.getKey();
            entry.setValue(previewArea(item));
            item.beginFrame(index++, item == hoveredPreview);
        }
    }

    /** True only while the visible preview still corresponds to its last painted source and clip. */
    public boolean isItemPreviewCurrent(@NonNull String id) {
        if (!(components.get(id) instanceof ItemComponent item)) return false;
        var area = previews.get(item);
        return area != null && area.equals(previewArea(item)) && item.current(this);
    }

    private boolean stalePreview(double x, double y) {
        if (previews.isEmpty()) return false;
        for (var part : reverseComponents()) {
            if (part instanceof ItemComponent item && item.preview()
                && PreviewArea.stale(previews.get(item), previewArea(item), x, y, () -> item.current(this))) return true;
            if (isComponentVisibleAt(part, x, y) && (isInteractive(part) || readOnlySlot(part))) break;
        }
        return false;
    }

    /**
     * Literal extra lines for a tooltip replacement. Pass the event's exact stack on the active screen.
     * An empty list is a match without extra lines. A null result means this preview does not own the tooltip.
     */
    public @Nullable List<String> previewTooltipLines(@Nullable ItemStack stack) {
        if (hoveredPreview == null || stack == null || stack.isEmpty()) return null;
        return hoveredPreview.tooltipLines(this, stack);
    }

    private void renderPreviewTooltip(GuiGraphicsExtractor graphics, int x, int y) {
        if (hoveredPreview != null) hoveredPreview.tooltip(this, graphics, x, y);
    }

    private void renderCursorAndTooltip(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, int lx, int ly) {
        val player = Minecraft.getInstance().player;
        if (player == null) return;
        val carried = player.containerMenu.getCarried();
        if (!carried.isEmpty()) {
            graphics.item(carried, mouseX - 8, mouseY - 8);
            graphics.itemDecorations(clientFont(), carried, mouseX - 8, mouseY - 8);
            return;
        }
        if (hoveredPreview != null) {
            renderPreviewTooltip(graphics, mouseX, mouseY);
            return;
        }
        if ("transparent".equalsIgnoreCase(resolveClientValue("ne-slot-frame"))) {
            GuiComponent hovered = componentAt(lx, ly);
            if (hovered != null && isMappedSlot(hovered)) {
                ItemStack stack = resolveSlotItem(hovered);
                if (stack != null && !stack.isEmpty()) {
                    graphics.setTooltipForNextFrame(clientFont(), stack, mouseX, mouseY);
                }
            }
        }
    }

    /** Renders a non-Screen interface such as the player list into a GUI layer. */
    public void renderStandalone(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        renderInterface(graphics, mouseX, mouseY, (graphics.guiHeight() - guiHeight()) / 2);
    }

    public void renderInterface(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, int top) {
        openOnce();
        refresh.frame();
        originX = (graphics.guiWidth() - guiWidth()) / 2;
        originY = top;
        drawInterface(graphics, mouseX, mouseY);
    }

    /** Validate the current scaled layout before obscuring any native controls. */
    public boolean renderNative(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean bottom,
                                @NonNull java.util.function.BooleanSupplier valid) {
        refresh.frame();
        int width = guiWidth(), height = guiHeight();
        if (width <= 0 || height <= 0 || width > graphics.guiWidth() || height > graphics.guiHeight()) return false;
        originX = (graphics.guiWidth() - width) / 2;
        originY = (graphics.guiHeight() - height) / (bottom ? 1 : 2);
        if (!valid.getAsBoolean()) return false;
        openOnce();
        drawInterface(graphics, mouseX, mouseY);
        return true;
    }

    /** Native screens own their own transactions and have no plugin GUI action session. */
    public boolean clickNative(double x, double y, int button) {
        return clickNative(x, y, button, shiftDown());
    }

    public boolean clickNative(double x, double y, int button, boolean shift) {
        val action = GuiControls.action(button);
        if (action == null) return false;
        val component = componentAt(x, y);
        if (component == null || isMappedSlot(component) || component instanceof InputComponent
            || ("middle".equals(action) && !allowsMiddle(component, false))) return false;
        if (isType(component, "checkbox") && button == InputConstants.MOUSE_BUTTON_LEFT) {
            val checked = !isChecked(component.id());
            setChecked(component.id(), checked);
            runActions(component, checked ? "checked" : "cancelled", Boolean.toString(checked));
        } else runPress(component, action, shift);
        return true;
    }

    private void drawInterface(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.fill(originX, originY, originX + guiWidth(), originY + guiHeight(), background());
        drawTitle(graphics, originX, originY);
        for (GuiComponent component : components.values()) {
            if (component.parent().isEmpty()) renderComponent(graphics, component, mouseX, mouseY);
        }
    }

    /** Renders this GUI at a tooltip anchor while keeping the normal GUI layout rules. */
    public void renderTooltip(@NonNull GuiGraphicsExtractor graphics, @NonNull ItemStack stack,
                              int anchorX, int anchorY,
                              int screenWidth, int screenHeight) {
        renderTooltip(graphics, ClientItemCondition.view(stack), anchorX, anchorY, screenWidth, screenHeight);
    }

    /** Share the rule matcher's encoded components for exactly one draw, including layout. */
    public void renderTooltip(@NonNull GuiGraphicsExtractor graphics, @NonNull ItemComponentView view,
                              int anchorX, int anchorY, int screenWidth, int screenHeight) {
        tooltipStack = view.getStack();
        try {
            refresh.renderTooltip(view::nodeValue, () -> drawTooltip(graphics, anchorX, anchorY, screenWidth, screenHeight));
        } finally {
            tooltipStack = ItemStack.EMPTY;
        }
    }

    @Override public @Nullable String tooltipValue(@NonNull ItemNodeQuery query) {
        return getTooltipStack().isEmpty() ? null : refresh.tooltipValue(query);
    }

    @Override public boolean hasTooltipVariables() { return tooltipInput != null; }

    private void drawTooltip(@NonNull GuiGraphicsExtractor graphics, int anchorX, int anchorY,
                             int screenWidth, int screenHeight) {
        val stack = getTooltipStack();
        refresh.frame();
        val input = new TooltipInput(itemId(stack), stack.getHoverName().getString(), stack.getCount(),
            anchorX, anchorY, screenWidth, screenHeight);
        if (!input.equals(tooltipInput)) {
            tooltipInput = input;
            invalidateEvaluators();
        }
        clientVariables.put("tooltip-item", input.item());
        clientVariables.put("tooltip-count", Integer.toString(input.count()));
        clientVariables.put("tooltip-name", input.name());
        clientVariables.put("screen-width", Integer.toString(screenWidth));
        clientVariables.put("screen-height", Integer.toString(screenHeight));
        setTooltipBounds(anchorX, anchorY, 0, 0);
        openOnce();
        val width = guiWidth();
        val height = guiHeight();
        int x = anchorX;
        int y = anchorY;
        if (x + width > screenWidth - 4) x = anchorX - width - 12;
        if (y + height > screenHeight - 4) y = screenHeight - height - 4;
        x = clamp(x, 4, Math.max(4, screenWidth - width - 4));
        y = clamp(y, 4, Math.max(4, screenHeight - height - 4));
        tooltipX = x;
        tooltipY = y;
        tooltipWidth = width;
        tooltipHeight = height;
        setTooltipBounds(x, y, width, height);
        originX = x;
        originY = y;
        ticks++;
        graphics.fill(x, y, x + width, y + height, background());
        drawTitle(graphics, x, y);
        for (GuiComponent component : components.values()) {
            if (component.parent().isEmpty()) renderComponent(graphics, component, anchorX, anchorY);
        }
    }

    public @NonNull String tooltipStateJson() {
        return "{\"active\":true,\"gui\":\"" + escape(guiId)
            + "\",\"x\":" + tooltipX + ",\"y\":" + tooltipY
            + ",\"width\":" + tooltipWidth + ",\"height\":" + tooltipHeight
            + ",\"components\":" + components.size() + "}";
    }

    private void openOnce() {
        if (opened || disposed) return;
        opened = true;
        motionEngine.resetOpenClock();
        if (!openActions.isEmpty()) NeigeEngineMod.actions().execute(openActions, this, "", "open", "");
    }

    public void closeResources() {
        if (disposed) return;
        disposed = true;
        if (dragButton >= 0) clearSlotGesture();
        surfaceItems.clear();
        for (var item : previews.keySet()) item.beginFrame(0, false);
        previews.clear();
        hoveredPreview = null;
        if (surface != null) {
            GuiSurface old = surface;
            surface = null;
            try {
                old.close();
            } catch (RuntimeException failure) {
                System.getLogger(GuiScreen.class.getName()).log(System.Logger.Level.WARNING, "GUI surface cleanup failed", failure);
            }
        }
        NeigeEngineMod.cancelPosts(this);
        if (opened && !closeActions.isEmpty()) {
            NeigeEngineMod.actions().execute(closeActions, this, "", "close", "")
                .thenRun(() -> recordLifecycle("client-close", guiId, sessionId, false));
        }
        media.close();
    }

    private void setTooltipBounds(int x, int y, int width, int height) {
        clientVariables.put("tooltip-x", Integer.toString(x));
        clientVariables.put("tooltip-y", Integer.toString(y));
        clientVariables.put("tooltip-width", Integer.toString(width));
        clientVariables.put("tooltip-height", Integer.toString(height));
        clientVariables.put("tipX", clientVariables.get("tooltip-x"));
        clientVariables.put("tipY", clientVariables.get("tooltip-y"));
        clientVariables.put("tipW", clientVariables.get("tooltip-width"));
        clientVariables.put("tipH", clientVariables.get("tooltip-height"));
    }

    public void renderComponent(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                                int mouseX, int mouseY) {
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
            if (component instanceof InputComponent input && input.getWidget() != null) layoutInput(input, bounds, false);
            component.render(this, graphics, bounds, mouseX, mouseY);
            val children = childrenOf(component.id());
            if (isType(component, "scroll")) {
                graphics.enableScissor(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height());
                try {
                    for (GuiComponent child : children) renderComponent(graphics, child, mouseX, mouseY);
                } finally {
                    graphics.disableScissor();
                }
            } else {
                for (GuiComponent child : children) renderComponent(graphics, child, mouseX, mouseY);
            }
        } finally {
            pose.popMatrix();
        }
    }

    @Override
    public @NonNull Font fontRenderer() {
        return clientFont();
    }

    @Override
    public <T> @Nullable T cachedValue(@NonNull String key, @NonNull java.util.function.Supplier<T> supplier) {
        return refresh.cached(key, supplier);
    }

    @Override
    public <T> @Nullable T cachedValue(@NonNull GuiComponent component, @NonNull String key,
                                       @NonNull java.util.function.Supplier<T> supplier) {
        GuiRefreshData policy = component.refresh();
        return refresh.cached(component.id(), policy, key, supplier);
    }

    @Override
    public @Nullable String originalValue(@NonNull String key, @Nullable String argument) {
        return originalScreen == null ? null : originalScreen.value(key, argument);
    }

    public void updateOriginalScreen(@Nullable OriginalScreenInfo value) {
        if (originalScreen == null || value == null) return;
        originalScreen = value;
        refresh.invalidate();
    }

    @Override
    public boolean isChecked(@NonNull String componentId) {
        return checkedComponents.getOrDefault(componentId, false);
    }

    @Override
    public void setComponentTranslation(@NonNull String componentId, float x, float y) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withTranslation(x, y));
        refresh.invalidate();
    }

    @Override
    public void setComponentScale(@NonNull String componentId, float x, float y) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withScale(x, y));
        refresh.invalidate();
    }

    @Override
    public void setComponentRotation(@NonNull String componentId, float degrees) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withRotation(degrees));
        refresh.invalidate();
    }

    @Override
    public void setComponentAlpha(@NonNull String componentId, float alpha) {
        componentTransforms.compute(componentId, (key, value) -> (value == null ? GuiComponentTransform.DEFAULT : value)
            .withAlpha(alpha));
        refresh.invalidate();
    }

    @Override
    public void resetComponentTransform(@NonNull String componentId) {
        componentTransforms.remove(componentId);
        refresh.invalidate();
    }

    @Override
    public @NonNull GuiComponentTransform componentTransform(@NonNull String componentId) {
        return motionEngine.applyTransform(componentId,
            componentTransforms.getOrDefault(componentId, GuiComponentTransform.DEFAULT));
    }

    @Override
    public boolean isHovered(@NonNull GuiComponent component, int mouseX, int mouseY) {
        return isComponentVisibleAt(component, mouseX, mouseY);
    }

    @Override
    public @NonNull List<GuiComponent> childrenOf(@NonNull String parent) {
        return children.getOrDefault(parent, List.of());
    }

    @Override
    public void drawColor(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                          int color, int endColor) {
        if (color == endColor) {
            graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), color);
        } else {
            graphics.fillGradient(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(),
                color, endColor);
        }
    }

    @Override
    public int applyAlpha(@NonNull GuiComponent component, int color) {
        return withAlpha(color, componentTransform(component.id()).alpha());
    }

    @Override
    public void drawTexture(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                            @NonNull GuiBounds bounds, @NonNull String path) {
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
            recordClientEvent("texture-error:" + component.id());
            drawColor(graphics, bounds, applyAlpha(component, component.color(this)),
                applyAlpha(component, component.endColor(this)));
        }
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
        try {
            UiTextureSpec.drawConfiguredTexture(graphics, this, component.id(), texture, bounds,
                componentTransform(component.id()).alpha());
        } catch (Throwable error) {
            recordClientEvent("media-render-error:" + component.id());
            drawColor(graphics, bounds, applyAlpha(component, component.color(this)),
                applyAlpha(component, component.endColor(this)));
        }
    }

    @Override
    public void drawItem(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                         @NonNull String item, int count) {
        drawStack(graphics, bounds, itemStack(item, count));
    }

    @Override
    public void drawTooltipItem(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                                @NonNull String item, int count) {
        if (tooltipStack.isEmpty() || tooltipInput == null || !item.equals(tooltipInput.item())) {
            drawItem(graphics, bounds, item, count);
            return;
        }
        int amount = Math.max(1, count);
        val stack = amount == tooltipStack.getCount() ? tooltipStack : tooltipStack.copyWithCount(amount);
        drawStack(graphics, bounds, stack);
    }

    private void drawStack(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                           @NonNull ItemStack stack) {
        if (stack.isEmpty()) return;
        val x = bounds.x() + Math.max(0, (bounds.width() - 16) / 2);
        val y = bounds.y() + Math.max(0, (bounds.height() - 16) / 2);
        graphics.item(stack, x, y);
        graphics.itemDecorations(clientFont(), stack, x, y);
    }

    @Override
    public @NonNull String slotItem(@NonNull GuiComponent component) {
        val identifier = component.identifier(this);
        GuiSlotData state = slotStates.get(component.id());
        if (state == null && !identifier.isBlank()) state = slotStates.get(identifier);
        if (state != null && !identifier.isBlank()) return state.item();
        val mapped = resolveClientSlot(identifier);
        if (mapped != null) return mapped.isEmpty() ? "minecraft:air" : itemId(mapped);
        return component.item(this);
    }

    @Override
    public int slotCount(@NonNull GuiComponent component) {
        val identifier = component.identifier(this);
        GuiSlotData state = slotStates.get(component.id());
        if (state == null && !identifier.isBlank()) state = slotStates.get(identifier);
        if (state != null && !identifier.isBlank()) return state.count();
        val mapped = resolveClientSlot(identifier);
        return mapped == null ? component.count(this) : mapped.getCount();
    }

    @Override
    public void drawScrollBar(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                              @NonNull GuiBounds bounds) {
        val maximum = maximumScroll(component);
        if (maximum <= 0 || bounds.width() < 6) return;
        int barHeight = Math.max(8, bounds.height() * bounds.height() / (bounds.height() + maximum));
        int barY = bounds.y() + (bounds.height() - barHeight) * scrollOffsets.getOrDefault(component.id(), 0) / maximum;
        graphics.fill(bounds.x() + bounds.width() - 4, barY, bounds.x() + bounds.width() - 1,
            barY + barHeight, 0xFFB0B0B0);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        GuiSurface local = surface();
        if (local != null) return local.pressed(event, doubleClick);
        val action = GuiControls.action(event.button());
        if (action == null || dragButton >= 0 || isDragging()) return false;
        event = localEvent(event);
        if (stalePreview(event.x(), event.y())) return true;
        for (GuiComponent component : reverseComponents()) {
            if (!isComponentVisibleAt(component, event.x(), event.y())) continue;
            if (!isInteractive(component)) {
                if (isType(component, "slot") && (readOnlySlot(component) || slotStyle != null && slotStyle.isDropOnOutside())) return false;
                continue;
            }
            if (component instanceof InputComponent input) {
                val widget = input.getWidget();
                if (widget == null || !widget.active || !widget.mouseClicked(event, doubleClick)) return false;
                if (getFocused() != widget) setFocused(widget);
                setDragging(event.button() == InputConstants.MOUSE_BUTTON_LEFT);
                return true;
            }
            if ("middle".equals(action) && !allowsMiddle(component, true)) return false;
            setFocused(null);
            if (isType(component, "checkbox") && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                toggleCheckbox(component);
                return true;
            }
            boolean shift = event.hasShiftDown();
            if (isMappedSlot(component) && slotStyle != null && !slotStyle.getClickSound().isEmpty()) {
                ClientUiSound.play(slotStyle.getClickSound(), 1.0F, 1.0F, slotStyle.getClickSoundCooldownMs());
            }
            if (isMappedSlot(component) && !shift
                && (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) {
                // Wait until release to distinguish a click from a multi-slot drag.
                dragButton = event.button();
                dragComponents.clear();
                dragComponents.put(component.id(), component.identifier(this));
                setDragging(true);
                return true;
            }
            runPress(component, action, shift);
            sendAction(component, action, "", shift);
            if (component.id().equals("close-button")) closeLocally();
            return true;
        }
        if ("middle".equals(action)) return false;
        setFocused(null);
        // A pass-through preview with no underlying target is still inside the GUI.
        for (var area : previews.values()) {
            if (area != null && area.contains(event.x(), event.y())) return false;
        }
        if (slotStyle != null && slotStyle.isDropOnOutside() && dragButton < 0 && originalScreen == null
            && (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) {
            val client = Minecraft.getInstance();
            val player = client.player;
            if (player != null && client.gui.screen() == this && !player.containerMenu.getCarried().isEmpty()) {
                String cmd = slotStyle.getDropCommand();
                if (!cmd.isEmpty()) {
                    if (player.connection == null) return false;
                    if (cmd.startsWith("/")) cmd = cmd.substring(1);
                    if (cmd.isBlank() || cmd.length() > 256 || cmd.chars().anyMatch(Character::isISOControl)) return false;
                    player.connection.sendCommand(cmd);
                } else if (client.gameMode != null) {
                    client.gameMode.handleContainerInput(
                        player.containerMenu.containerId,
                        AbstractContainerMenu.SLOT_CLICKED_OUTSIDE,
                        event.button(),
                        ContainerInput.PICKUP,
                        player
                    );
                } else {
                    return false;
                }
                if (!slotStyle.getClickSound().isEmpty()) {
                    ClientUiSound.play(slotStyle.getClickSound(), 1.0F, 1.0F, slotStyle.getClickSoundCooldownMs());
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double deltaX, double deltaY) {
        GuiSurface local = surface();
        if (local != null) return local.dragged(event, deltaX, deltaY);
        event = localEvent(event);
        if (stage != null) {
            deltaX /= stage.logicalScale();
            deltaY /= stage.logicalScale();
        }
        if (dragButton == event.button() && dragButton >= 0) {
            GuiComponent component = componentAt(event.x(), event.y());
            if (component != null && isMappedSlot(component)) {
                dragComponents.putIfAbsent(component.id(), component.identifier(this));
            }
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        GuiSurface local = surface();
        if (local != null) return local.released(event);
        event = localEvent(event);
        if (dragButton == event.button() && dragButton >= 0) {
            // A server update or local action may have hidden or rebound a slot during the gesture.
            for (val entry : dragComponents.entrySet()) {
                val component = components.get(entry.getKey());
                if (component == null || !isComponentVisible(entry.getKey()) || !isInteractive(component)
                    || !entry.getValue().equals(component.identifier(this))) {
                    clearSlotGesture();
                    return true;
                }
            }
            val slots = new ArrayList<>(dragComponents.keySet());
            boolean left = dragButton == InputConstants.MOUSE_BUTTON_LEFT;
            clearSlotGesture();
            if (slots.size() > 1) {
                sendSlotDrag(slots, left ? 0 : 1);
            } else {
                val component = components.get(slots.get(0));
                String action = left ? "click" : "right";
                runActions(component, action, "");
                sendAction(component, action, "", false);
                if (component.id().equals("close-button")) closeLocally();
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    private void clearSlotGesture() {
        dragButton = -1;
        dragComponents.clear();
        setDragging(false);
    }

    @Override
    public boolean charTyped(@NonNull net.minecraft.client.input.CharacterEvent event) {
        GuiSurface local = surface();
        return local != null ? local.typed(event) : super.charTyped(event);
    }

    private boolean canSubmit(@NonNull InputComponent input) {
        if (!isComponentVisible(input.id()) || !isInteractive(input) || !inputInView(input, bounds(input))) return false;
        for (GuiComponent part = input; part != null; part = components.get(part.parent())) {
            if (componentTransform(part.id()).alpha() <= 0.004F) return false;
        }
        return true;
    }

    private void syncEnterKeys() {
        enterKeys.sync(InputConstants.isKeyDown(InputConstants.KEY_RETURN),
            InputConstants.isKeyDown(InputConstants.KEY_NUMPADENTER));
    }

    @Override
    public boolean keyReleased(@NonNull KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            enterKeys.release(event.key() == InputConstants.KEY_NUMPADENTER);
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        GuiSurface local = surface();
        if (local != null) return local.key(event) || super.keyPressed(event);
        if (!inputs.isEmpty() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            val first = enterKeys.press(event.key() == InputConstants.KEY_NUMPADENTER);
            val client = Minecraft.getInstance();
            if (!disposed && client.gui.screen() == this && client.isWindowActive() && client.gui.overlay() == null) {
                val input = defaultInput();
                if (input != null) {
                    val soleUnfocused = inputs.size() == 1 && getFocused() == null;
                    if ((soleUnfocused || getFocused() == input.getWidget()) && canSubmit(input)
                        && input.enter(this, soleUnfocused, first)) return true;
                }
            }
        }
        if (event.key() == InputConstants.KEY_TAB && !inputs.isEmpty()) {
            val step = event.hasShiftDown() ? -1 : 1;
            int index = inputs.indexOf(activeInput());
            if (index == -1 && step < 0) index = 0;
            for (int i = 0; i < inputs.size(); i++) {
                index = Math.floorMod(index + step, inputs.size());
                val input = inputs.get(index);
                if (input.getWidget() == null || !input.getWidget().active) continue;
                setFocused(input.getWidget());
                return true;
            }
            return false;
        }
        if (getFocused() == null && event.key() >= InputConstants.KEY_1 && event.key() <= InputConstants.KEY_9) {
            GuiComponent component = components.get(hoveredComponent);
            if (component != null && isMappedSlot(component)) {
                sendSlotNumber(component, event.key() - InputConstants.KEY_1);
                return true;
            }
        }
        if (!closeKey.isEmpty() && originalScreen == null && !disposed && minecraft.gui.screen() == this
            && minecraft.gui.overlay() == null && minecraft.isWindowActive()
            && GuiControls.closes(closeKey, InputConstants.getKey(event).getName(),
                getFocused() != null || activeInput() != null, dragButton >= 0 || isDragging())) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        GuiSurface local = surface();
        if (local != null) { local.moved(mouseX, mouseY); return; }
        super.mouseMoved(mouseX, mouseY);
        if (stage != null) { mouseX = stage.toLocalX(mouseX); mouseY = stage.toLocalY(mouseY); }
        String next = "";
        for (GuiComponent component : reverseComponents()) {
            if (isComponentVisibleAt(component, mouseX, mouseY) && isInteractive(component)) {
                next = component.id();
                break;
            }
        }
        if (next.equals(hoveredComponent)) return;
        if (!hoveredComponent.isEmpty()) {
            GuiComponent previous = components.get(hoveredComponent);
            if (previous != null) trigger(previous, "leave", "");
        }
        hoveredComponent = next;
        if (!next.isEmpty()) {
            GuiComponent entered = components.get(next);
            if (entered != null && isMappedSlot(entered) && slotStyle != null && !slotStyle.getHoverSound().isEmpty()) {
                ClientUiSound.play(slotStyle.getHoverSound(), 1.0F, 1.0F, slotStyle.getHoverSoundCooldownMs());
            }
            trigger(entered, "hover", "");
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double xAmount, double yAmount) {
        GuiSurface local = surface();
        if (local != null) return local.scrolled(mouseX, mouseY, xAmount, yAmount);
        if (stage != null) { mouseX = stage.toLocalX(mouseX); mouseY = stage.toLocalY(mouseY); }
        for (GuiComponent component : reverseComponents()) {
            if (component instanceof InputComponent input && input.getWidget() instanceof MultiLineEditBox box
                && isComponentVisibleAt(input, mouseX, mouseY) && box.mouseScrolled(mouseX, mouseY, xAmount, yAmount)) {
                return true;
            }
            if (!isType(component, "scroll") || !isComponentVisibleAt(component, mouseX, mouseY)) continue;
            int old = scrollOffsets.getOrDefault(component.id(), 0);
            int next = clamp(old - (int) Math.round(yAmount * component.scrollStep(this)), 0, maximumScroll(component));
            if (next != old) {
                scrollOffsets.put(component.id(), next);
                updateInputVisibility();
            }
            String value = Integer.toString(next - old);
            runActions(component, "scroll", value);
            sendAction(component, "scroll", value);
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        CLOSED.incrementAndGet();
        lastClosed = guiId + ":" + sessionHash(sessionId);
        recordLifecycle("close", guiId, sessionId, Minecraft.getInstance().gui.screen() == this);
        if (originalScreen == null) sendAction("", "close", "");
        if (Minecraft.getInstance().gui.screen() == this) closeLocally();
    }

    @Override
    public void removed() {
        REMOVED.incrementAndGet();
        lastRemoved = guiId + ":" + sessionHash(sessionId);
        recordLifecycle("removed", guiId, sessionId, Minecraft.getInstance().gui.screen() == this);
        closeResources();
        super.removed();
    }

    public void updateVariables(@NonNull NbtCompound data) {
        long sequence = data.getLong("update-sequence", -1L);
        if (sequence >= 0 && sequence <= lastUpdateSequence) return;
        if (sequence >= 0) lastUpdateSequence = sequence;
        refresh.invalidate();
        refresh.sectionCache().clear();
        data.values().forEach((key, value) -> {
            if (!"slots".equals(key) && !"session".equals(key) && !"update-sequence".equals(key)) {
                variables.put(key, value.asString(""));
            }
        });
        NbtCompound slots = data.getCompound("slots");
        if (slots != null) {
            slots.values().forEach((key, value) -> {
                if (value.type() == pers.neige.engine.common.nbt.NbtTag.Type.COMPOUND) {
                    slotStates.put(key, GuiSlotData.fromNbt((NbtCompound) value.value()));
                }
            });
        }
        for (val input : inputs) input.refreshSource(this);
        updateInputVisibility();
    }

    public @NonNull String agentTestStateJson() {
        StringBuilder result = new StringBuilder("{\"active\":true,\"gui\":\"")
            .append(escape(guiId)).append("\",\"title\":\"").append(escape(title()))
            .append("\",\"refresh\":{\"mode\":\"").append(escape(refresh.mode()))
            .append("\",\"tick-cooldown\":").append(refresh.tickCooldown())
            .append(",\"frame-cooldown\":").append(refresh.frameCooldown()).append('}')
            .append(",\"variables\":").append(mapJson(variables))
            .append(",\"client-variables\":").append(mapJson(clientVariables))
            .append(",\"checked\":").append(booleanMapJson(checkedComponents))
            .append(",\"scroll-offsets\":").append(integerMapJson(scrollOffsets))
            .append(",\"hidden-components\":").append(listJson(hiddenComponents))
            .append(",\"client-events\":").append(listJson(clientEvents))
            .append(",\"ui-sounds\":").append(ClientUiSound.recentJson())
            .append(",\"media-pack-revision\":").append(media.getPackRevision())
            .append(",\"last-update-sequence\":").append(lastUpdateSequence)
            .append(",\"input-focused\":").append(activeInput() != null)
            .append(",\"focused-input\":\"").append(escape(guiValue("focused-input", null))).append('"');
        if (titleFont != null) result.append(",\"title-width\":").append(titleWidth);
        val inputSpec = defaultInput();
        if (inputSpec != null && inputSpec.getWidgetFont() != null && inputSpec.getWidget() instanceof EditBox input) {
            result.append(",\"input-width\":").append(input.getScreenX(input.getValue().length()) - input.getX())
                .append(",\"input-cursor\":").append(input.getCursorPosition())
                .append(",\"input-font-revision\":").append(inputSpec.getFontRevision());
        }
        result.append(",\"components\":[");
        int index = 0;
        for (GuiComponent component : components.values()) {
            if (index++ > 0) result.append(',');
            val cell = screenBounds(component);
            result.append("{\"id\":\"").append(escape(component.id())).append("\",\"parent\":\"")
                .append(escape(component.parent())).append("\",\"type\":\"").append(escape(component.type()))
                .append("\",\"implementation\":\"").append(escape(component.getClass().getName()))
                .append("\",\"refresh-mode\":\"").append(component.refresh() == null ? refresh.mode() : component.refresh().mode())
                .append("\",\"text\":\"").append(escape(component.text(this))).append("\",\"visible\":")
                .append(isComponentVisible(component.id()))
                .append(",\"x\":").append(component.x(this))
                .append(",\"y\":").append(component.y(this))
                .append(",\"screen-x\":").append(cell.x())
                .append(",\"screen-y\":").append(cell.y())
                .append(",\"width\":").append(component.width(this))
                .append(",\"height\":").append(component.height(this))
                .append(",\"color\":").append(component.color(this))
                .append(",\"fill-frames\":").append(component.fillFrames())
                .append(",\"fill-state\":\"").append(component.fillState()).append('"')
                .append(",\"fill-color\":").append(component.fillColor())
                .append(",\"transform\":{\"x\":").append(componentTransform(component.id()).x())
                .append(",\"y\":").append(componentTransform(component.id()).y())
                .append(",\"scale-x\":").append(componentTransform(component.id()).scaleX())
                .append(",\"scale-y\":").append(componentTransform(component.id()).scaleY())
                .append(",\"rotation\":").append(componentTransform(component.id()).rotation())
                .append(",\"alpha\":").append(componentTransform(component.id()).alpha()).append('}')
                .append(",\"item\":\"").append(escape(component.item(this)))
                .append("\",\"count\":").append(component.count(this))
                .append(",\"identifier\":\"").append(escape(component.identifier(this)))
                .append("\",\"mapped-item\":\"").append(escape(slotItem(component)))
                .append("\",\"mapped-count\":").append(slotCount(component));
            component.appendTextState(result);
            if (component instanceof InputComponent input) {
                result.append(",\"value\":\"").append(escape(input.getValue())).append('"');
                if (input.getWidget() instanceof MultiLineEditBox box) {
                    result.append(",\"scroll\":").append(box.scrollAmount())
                        .append(",\"max-scroll\":").append(box.maxScrollAmount());
                }
            }
            if (isMedia(component)) {
                result.append(",\"media-status\":\"").append(escape(media.status(component.id())))
                    .append("\",\"media-frame\":").append(media.frameIndex(component.id()));
            }
            if (isType(component, "checkbox")) {
                result.append(",\"checked\":").append(isChecked(component.id()));
            }
            Map<String, Object> replacements = component.imageReplacements(this);
            if (!replacements.isEmpty()) {
                result.append(",\"image-replacements\":").append(stringListJson(replacements.keySet()));
            }
            if (isType(component, "entity")) {
                result.append(",\"entity\":\"").append(escape(component.entity(this)))
                    .append("\",\"entity-type\":\"").append(escape(component.entityType(this)))
                    .append("\",\"entity-player\":\"").append(escape(component.entityPlayer(this)))
                    .append("\",\"display-name\":\"").append(escape(component.displayName(this)))
                    .append("\",\"entity-scale\":").append(component.entityScale(this))
                    .append(",\"hide-name\":").append(component.hideName(this));
            }
            result.append('}');
        }
        return result.append("],\"input\":\"").append(escape(inputValue(null)))
            .append("\"}").toString();
    }

    public static @NonNull String lifecycleStateJson() {
        StringBuilder history = new StringBuilder("[");
        synchronized (LIFECYCLE) {
            int index = 0;
            for (String entry : LIFECYCLE) {
                if (index++ > 0) history.append(',');
                history.append('"').append(escape(entry)).append('"');
            }
        }
        return "{\"created\":" + CREATED.get() + ",\"closed\":" + CLOSED.get()
            + ",\"removed\":" + REMOVED.get() + ",\"last-created\":\""
            + escape(lastCreated) + "\",\"last-closed\":\"" + escape(lastClosed)
            + "\",\"last-removed\":\"" + escape(lastRemoved) + "\",\"history\":"
            + history.append(']').append('}');
    }

    private static void recordLifecycle(@NonNull String type, @NonNull String guiId,
                                        @Nullable String sessionId, boolean current) {
        String value = type + ":" + guiId + ":" + sessionHash(sessionId) + ":current=" + current;
        synchronized (LIFECYCLE) {
            while (LIFECYCLE.size() >= 32) LIFECYCLE.removeFirst();
            LIFECYCLE.addLast(value);
        }
    }

    private static @NonNull String sessionHash(@Nullable String sessionId) {
        return sessionId == null || sessionId.isBlank() ? "" : Integer.toHexString(sessionId.hashCode());
    }

    public boolean agentTestClick(@NonNull String id) {
        GuiComponent component = components.get(id);
        if (component == null || !isInteractive(component)) return false;
        if (isType(component, "checkbox")) toggleCheckbox(component);
        else trigger(component, "click", "");
        if (component.id().equals("close-button")) closeLocally();
        return true;
    }

    public boolean agentTestSlotClick(@NonNull String id, @NonNull String button, @NonNull String shift) {
        GuiComponent component = components.get(id);
        if (component == null || !isType(component, "slot") || !isInteractive(component)) return false;
        String action = "right".equalsIgnoreCase(button) ? "right" : "click";
        String value = "true".equalsIgnoreCase(shift) ? "true" : "false";
        runActions(component, action, "");
        sendAction(component, action, "", Boolean.parseBoolean(value));
        return true;
    }

    /** Structured test entry point for a vanilla-style drag across mapped slots. */
    public boolean agentTestSlotDrag(@NonNull String ids, @NonNull String button) {
        val values = new ArrayList<String>();
        for (String value : ids.split(",")) {
            String id = value.trim();
            GuiComponent component = components.get(id);
            if (component == null || !isMappedSlot(component) || !isInteractive(component)) return false;
            values.add(id);
        }
        if (values.isEmpty()) return false;
        int drag = "right".equalsIgnoreCase(button) ? 1 : 0;
        sendSlotDrag(values, drag);
        return true;
    }

    /** Structured test entry point for a vanilla number-key swap. */
    public boolean agentTestSlotNumber(@NonNull String id, @NonNull String hotbarSlot) {
        GuiComponent component = components.get(id);
        if (component == null || !isMappedSlot(component) || !isInteractive(component)) return false;
        int slot;
        try {
            slot = Integer.parseInt(hotbarSlot);
        } catch (NumberFormatException error) {
            return false;
        }
        if (slot < 0 || slot > 8) return false;
        sendSlotNumber(component, slot);
        return true;
    }

    public boolean agentTestToggle(@NonNull String id) {
        GuiComponent component = components.get(id);
        if (component == null || !isType(component, "checkbox")) return false;
        toggleCheckbox(component);
        return true;
    }

    public boolean agentTestScroll(@NonNull String id, @NonNull String amount) {
        GuiComponent component = components.get(id);
        if (component == null || !isType(component, "scroll")) return false;
        int old = scrollOffsets.getOrDefault(id, 0);
        int next = clamp(old + Integer.parseInt(amount), 0, maximumScroll(component));
        scrollOffsets.put(id, next);
        updateInputVisibility();
        String value = Integer.toString(next - old);
        runActions(component, "scroll", value);
            sendAction(component, "scroll", value);
        return true;
    }

    public boolean agentTestType(@NonNull String value) {
        val input = defaultInput();
        if (input == null) return false;
        input.setValue(value);
        invalidateEvaluators();
        trigger(input, "change", input.getValue());
        return true;
    }

    public boolean agentTestClose() {
        onClose();
        return true;
    }

    public @NonNull Map<String, String> clientVariablesSnapshot() {
        return new LinkedHashMap<>(clientVariables);
    }

    public void setClientVariable(@NonNull String key, @NonNull String value) {
        clientVariables.put(key, value);
        invalidateEvaluators();
    }

    @Override
    public void invalidateEvaluators() {
        refresh.invalidate();
        refresh.sectionCache().clear();
    }

    public @NonNull String resolveClientValue(@NonNull String key) {
        String value = clientVariables.get(key);
        if (value != null) return value;
        return variables.getOrDefault(key, "");
    }

    public void setComponentVisible(@NonNull String componentId, boolean visible) {
        if (visible) hiddenComponents.remove(componentId);
        else hiddenComponents.add(componentId);
        updateInputVisibility();
    }

    private void updateInputVisibility() {
        for (val input : inputs) if (input.getWidget() != null) updateInputState(input, bounds(input));
    }

    private void updateInputState(@NonNull InputComponent input, @NonNull GuiBounds box) {
        val widget = input.getWidget();
        if (widget == null) return;
        widget.visible = isComponentVisible(input.id());
        widget.active = widget.visible && isInteractive(input) && inputInView(input, box);
        if (!widget.active && widget.isFocused()) setFocused(null);
    }

    /** Keyboard focus requires at least one pixel inside the combined scroll scissors. */
    private boolean inputInView(@NonNull InputComponent input, @NonNull GuiBounds box) {
        int left = Math.max(0, box.x()), top = Math.max(0, box.y());
        long right = Math.min(width, (long) box.x() + box.width());
        long bottom = Math.min(height, (long) box.y() + box.height());
        for (var parent = components.get(input.parent()); parent != null; parent = components.get(parent.parent())) {
            if (!isType(parent, "scroll")) continue;
            val clip = bounds(parent);
            left = Math.max(left, clip.x());
            top = Math.max(top, clip.y());
            right = Math.min(right, (long) clip.x() + clip.width());
            bottom = Math.min(bottom, (long) clip.y() + clip.height());
        }
        return left < right && top < bottom;
    }

    public boolean isComponentVisible(@NonNull String componentId) {
        if (hiddenComponents.contains(componentId) || motionEngine.isHiddenByMotion(componentId)) return false;
        GuiComponent component = components.get(componentId);
        if (component instanceof ItemComponent item && !item.shown(this)) return false;
        if (component == null || component.parent().isEmpty()) return true;
        return isComponentVisible(component.parent());
    }

    public void setChecked(@NonNull String componentId, boolean checked) {
        GuiComponent component = components.get(componentId);
        if (component != null && isType(component, "checkbox")) checkedComponents.put(componentId, checked);
    }

    public void recordClientEvent(@NonNull String event) {
        if (clientEvents.size() >= 100) clientEvents.remove(0);
        clientEvents.add(event);
    }

    public void closeLocally() {
        if (!disposed && Minecraft.getInstance().gui.screen() == this) Minecraft.getInstance().setScreenAndShow(null);
    }

    private void trigger(@Nullable GuiComponent component, @NonNull String action, @NonNull String value) {
        if (component == null) return;
        runActions(component, action, value);
        sendAction(component, action, value);
    }

    private void toggleCheckbox(@NonNull GuiComponent component) {
        boolean checked = isChecked(component.id());
        String group = component.group(this);
        if (checked && !group.isEmpty() && !component.groupUncheckable(this)) return;
        boolean next = !checked;
        if (next && !group.isEmpty()) {
            for (GuiComponent other : components.values()) {
                if (other.id().equals(component.id()) || !isType(other, "checkbox")
                    || !group.equals(other.group(this)) || !isChecked(other.id())) continue;
                checkedComponents.put(other.id(), false);
                runActions(other, "cancelled", "false");
            }
        }
        checkedComponents.put(component.id(), next);
        trigger(component, next ? "checked" : "cancelled", Boolean.toString(next));
    }

    private void sendAction(@Nullable GuiComponent component, @NonNull String action, @NonNull String value) {
        sendAction(component, action, value, shiftDown());
    }

    private void sendAction(@Nullable GuiComponent component, @NonNull String action,
                            @NonNull String value, boolean shift) {
        if (component != null && !serverActionEnabled(component, action)) return;
        String componentId = component == null ? "" : component.id();
        if (minecraft.player == null || minecraft.player.connection == null) {
            NeigeEngineMod.recordClientAction(guiId, componentId, action, sessionId, false);
            return;
        }
        NbtCompound data = new NbtCompound().putString("component", componentId)
            .putString("action", action).putString("value", value);
        if (!sessionId.isBlank()) data.putString("session", sessionId);
        if (component != null && isType(component, "slot") && ("click".equals(action) || "right".equals(action))) {
            data.putBoolean("slot-interaction", true)
                .putString("identifier", component.identifier(this))
                .putBoolean("shift", shift);
        }
        NeigeEngineMod.queueClientAction(new GuiActionPayload("action", guiId, NbtCodec.encode(data)),
            guiId, componentId, action, sessionId);
    }

    private void sendSlotDrag(@NonNull List<String> componentIds, int button) {
        if (componentIds.isEmpty()) return;
        String componentId = componentIds.get(0);
        GuiComponent component = components.get(componentId);
        if (component == null || !isMappedSlot(component)) return;
        NbtList slots = NbtList.fromIterable(componentIds);
        NbtCompound data = new NbtCompound().putString("component", componentId)
            .putString("action", "drag").putString("value", Integer.toString(button))
            .putBoolean("slot-interaction", true).putInt("drag-button", button)
            .putString("identifier", component.identifier(this)).putList("components", slots);
        if (!sessionId.isBlank()) data.putString("session", sessionId);
        runActions(component, "drag", Integer.toString(button));
        if (!serverActionEnabled(component, "drag")) return;
        NeigeEngineMod.queueClientAction(new GuiActionPayload("action", guiId, NbtCodec.encode(data)),
            guiId, componentId, "drag", sessionId);
    }

    private void sendSlotNumber(@NonNull GuiComponent component, int hotbarSlot) {
        NbtCompound data = new NbtCompound().putString("component", component.id())
            .putString("action", "number-key").putString("value", Integer.toString(hotbarSlot))
            .putBoolean("slot-interaction", true).putInt("hotbar-slot", hotbarSlot)
            .putString("identifier", component.identifier(this));
        if (!sessionId.isBlank()) data.putString("session", sessionId);
        runActions(component, "number-key", Integer.toString(hotbarSlot));
        if (!serverActionEnabled(component, "number-key")) return;
        NeigeEngineMod.queueClientAction(new GuiActionPayload("action", guiId, NbtCodec.encode(data)),
            guiId, component.id(), "number-key", sessionId);
    }

    private boolean serverActionEnabled(@NonNull GuiComponent component, @NonNull String action) {
        if (isType(component, "slot") && ("click".equals(action) || "right".equals(action)
            || "drag".equals(action) || "number-key".equals(action))) return true;
        return component.serverActionEnabled(action);
    }

    private void sendAction(@Nullable String component, @NonNull String action, @NonNull String value) {
        if (minecraft.player == null || minecraft.player.connection == null) {
            NeigeEngineMod.recordClientAction(guiId, component == null ? "" : component, action, sessionId, false);
            return;
        }
        NbtCompound data = new NbtCompound().putString("component", component == null ? "" : component)
            .putString("action", action).putString("value", value);
        if (!sessionId.isBlank()) data.putString("session", sessionId);
        NeigeEngineMod.queueClientAction(new GuiActionPayload("action", guiId, NbtCodec.encode(data)),
            guiId, component == null ? "" : component, action, sessionId);
    }

    private static boolean allowsMiddle(@NonNull GuiComponent component, boolean server) {
        return GuiControls.acceptsMiddle(component.type(), component.clientActions().containsKey("middle")
            || server && component.serverActionEnabled("middle"));
    }

    private void runPress(@NonNull GuiComponent component, @NonNull String action, boolean shift) {
        GuiControls.runPress(NeigeEngineMod.actions(), this, component.id(), component.clientActions(), action, shift);
    }

    private void runActions(@Nullable GuiComponent component, @NonNull String action, @NonNull String value) {
        if (component == null) return;
        List<Action> actions = component.clientActions().get(action);
        if (actions != null) NeigeEngineMod.actions().execute(actions, this, component.id(), action, value);
    }

    private @NonNull List<GuiComponent> reverseComponents() {
        val result = new ArrayList<GuiComponent>(components.values());
        java.util.Collections.reverse(result);
        return result;
    }

    public @Nullable GuiBounds componentBounds(@NonNull String id) {
        val component = components.get(id);
        return component == null || !isComponentVisible(id) ? null : screenBounds(component);
    }

    private @NonNull GuiBounds screenBounds(@NonNull GuiComponent component) {
        val box = bounds(component);
        if (surface != null || stage == null) return box;
        if (component.parent().isEmpty() && component.id().startsWith("bg-full-")) return new GuiBounds(0, 0, width, height);
        return new GuiBounds(Math.round(stage.toScreenGuiX(box.x())), Math.round(stage.toScreenGuiY(box.y())),
            Math.round(box.width() * stage.logicalScale()), Math.round(box.height() * stage.logicalScale()));
    }

    public @Nullable GuiBounds nativeBounds(@NonNull String id) {
        val box = componentBounds(id);
        if (box == null) return null;
        val component = components.get(id);
        // A partially clipped or transformed anchor is unsafe for forwarding native input.
        for (var part = component; part != null; part = components.get(part.parent())) {
            if (!componentTransform(part.id()).equals(GuiComponentTransform.DEFAULT)) return null;
            if (part != component && isType(part, "scroll")
                && (!componentAt(box.x(), box.y(), part)
                || !componentAt(box.x() + box.width() - 1, box.y() + box.height() - 1, part))) return null;
        }
        return box;
    }

    @Override
    public @NonNull GuiBounds bounds(@NonNull GuiComponent component) {
        GuiSurface local = surface();
        if (local != null) return local.bounds(component.id());
        var x = originX + component.x(this);
        var y = originY + component.y(this);
        var child = component;
        var parent = components.get(component.parent());
        while (parent != null) {
            val layout = parent.layout();
            if (layout != null) {
                int index = cellIndices.get(child.id());
                int across = layout.across(parent.width(this));
                x += layout.x(index, across);
                y += layout.y(index, across);
            }
            x += parent.x(this);
            y += parent.y(this);
            if (isType(parent, "scroll")) y -= scrollOffsets.getOrDefault(parent.id(), 0);
            child = parent;
            parent = components.get(parent.parent());
        }
        return new GuiBounds(x, y, component.width(this), component.height(this));
    }

    private boolean componentAt(double mouseX, double mouseY, @NonNull GuiComponent component) {
        if (component instanceof InputComponent input && input.getWidget() instanceof MultiLineEditBox box) {
            return box.isMouseOver(mouseX, mouseY);
        }
        GuiBounds bounds = bounds(component);
        return mouseX >= bounds.x() && mouseX < bounds.x() + bounds.width()
            && mouseY >= bounds.y() && mouseY < bounds.y() + bounds.height();
    }

    private @Nullable GuiComponent componentAt(double mouseX, double mouseY) {
        for (GuiComponent component : reverseComponents()) {
            if (isComponentVisibleAt(component, mouseX, mouseY) && isInteractive(component)) return component;
        }
        return null;
    }

    private boolean isComponentVisibleAt(@NonNull GuiComponent component, double mouseX, double mouseY) {
        if (!isComponentVisible(component.id()) || !componentAt(mouseX, mouseY, component)) return false;
        GuiComponent parent = components.get(component.parent());
        while (parent != null) {
            if (isType(parent, "scroll") && !componentAt(mouseX, mouseY, parent)) return false;
            parent = components.get(parent.parent());
        }
        return true;
    }

    private boolean isInteractive(@NonNull GuiComponent component) {
        if (readOnlySlot(component)) return false;
        if (component instanceof InputComponent) return component.interact(this) && component.acceptsPointer(this);
        boolean mappedSlot = isType(component, "slot") && !component.identifier(this).isBlank();
        return (component.acceptsPointer(this) || mappedSlot)
            && (!isType(component, "slot") || component.interact(this));
    }

    private boolean isMappedSlot(@NonNull GuiComponent component) {
        if (!isType(component, "slot")) return false;
        String ident = component.identifier(this);
        return !ident.isBlank() && !"player_held".equalsIgnoreCase(ident);
    }

    private boolean readOnlySlot(@NonNull GuiComponent component) {
        return isType(component, "slot") && "player_held".equalsIgnoreCase(component.identifier(this));
    }

    @Override
    public int maximumScroll(@NonNull GuiComponent scroll) {
        return Math.max(0, contentBottom(scroll) - Math.max(0, scroll.height(this)));
    }

    private int contentBottom(@NonNull GuiComponent parent) {
        int bottom = 0;
        val layout = parent.layout();
        int across = layout == null ? 1 : layout.across(parent.width(this));
        for (GuiComponent child : childrenOf(parent.id())) {
            int y = child.y(this);
            if (layout != null) y += layout.y(cellIndices.get(child.id()), across) + layout.padding();
            bottom = Math.max(bottom, y + child.height(this));
            if (!isType(child, "scroll")) bottom = Math.max(bottom, y + contentBottom(child));
        }
        return bottom;
    }

    @Override
    public @NonNull String currentFrame(@NonNull GuiComponent component) {
        val frames = component.frames(this);
        if (frames.isEmpty()) return component.path(this);
        int period = Math.max(1, component.hz(this) / 50);
        int index = (int) ((ticks / period) % frames.size());
        return frames.get(index);
    }

    private static @Nullable Identifier texture(@Nullable String path) {
        if (path == null || path.isBlank() || path.startsWith("url<->") || path.startsWith("base64<->")) return null;
        String value = path.startsWith("local<->") ? path.substring("local<->".length()) : path;
        if (value.startsWith("/")) value = value.substring(1);
        return value.contains(":") ? Identifier.tryParse(value) : Identifier.tryBuild("neigeengine", value);
    }

    private static @NonNull ItemStack itemStack(@NonNull String id, int count) {
        try {
            var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
            if (item == null) return ItemStack.EMPTY;
            return new ItemStack(item, Math.max(1, count));
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static int withAlpha(int color, float alpha) {
        int sourceAlpha = color >>> 24;
        if (sourceAlpha == 0) sourceAlpha = 255;
        int result = Math.round(sourceAlpha * Math.max(0F, Math.min(1F, alpha)));
        return (color & 0x00FFFFFF) | (result << 24);
    }

    private @NonNull Font clientFont() {
        return font == null ? Minecraft.getInstance().font : font;
    }

    private @Nullable ItemStack resolveClientSlot(@NonNull String rawIdentifier) {
        val client = Minecraft.getInstance();
        if (rawIdentifier == null || rawIdentifier.isBlank() || client.player == null) return null;
        String identifier = rawIdentifier.trim();
        String lower = identifier.toLowerCase(java.util.Locale.ROOT);
        String value = identifier;
        boolean germAlias = false;
        if (lower.startsWith("germmod_backpack_")) {
            value = "player_" + identifier.substring("germmod_backpack_".length());
            lower = value.toLowerCase(java.util.Locale.ROOT);
        } else if (lower.startsWith("germmod_")) {
            germAlias = true;
            value = identifier.substring("germmod_".length());
            lower = value.toLowerCase(java.util.Locale.ROOT);
        }
        if (lower.startsWith("player_")) {
            value = value.substring("player_".length());
        } else if (lower.startsWith("container_")) {
            String index = value.substring("container_".length());
            try {
                int slot;
                if (index.matches("\\d+")) slot = Integer.parseInt(index);
                else {
                    String[] coordinates = index.split("[,xX]");
                    if (coordinates.length != 2) return ItemStack.EMPTY;
                    slot = (Integer.parseInt(coordinates[1]) - 1) * 9
                        + Integer.parseInt(coordinates[0]) - 1;
                }
                if (slot >= 0 && slot < client.player.containerMenu.slots.size()) {
                    return client.player.containerMenu.slots.get(slot).getItem().copy();
                }
                return ItemStack.EMPTY;
            } catch (NumberFormatException ignored) {
                return resolveNamedPlayerSlot(value);
            }
        } else if (!germAlias && !lower.startsWith("player_")) {
            return null;
        }
        return resolveNamedPlayerSlot(value);
    }

    private @NonNull ItemStack resolveNamedPlayerSlot(@NonNull String value) {
        val client = Minecraft.getInstance();
        val inventory = client.player.getInventory();
        try {
            if (value.matches("\\d+")) {
                int slot = Integer.parseInt(value);
                return slot >= 0 && slot < inventory.getContainerSize()
                    ? inventory.getItem(slot).copy() : ItemStack.EMPTY;
            }
        } catch (NumberFormatException ignored) {
            return ItemStack.EMPTY;
        }
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "current", "selected", "held" -> inventory.getSelectedItem().copy();
            case "mainhand", "main-hand", "main_hand" -> client.player.getMainHandItem().copy();
            case "offhand", "off-hand", "off_hand", "shield" -> client.player.getOffhandItem().copy();
            case "head", "helmet", "armor_helmet", "armour_helmet"
                -> client.player.getItemBySlot(EquipmentSlot.HEAD).copy();
            case "chest", "chestplate", "armor_chestplate", "armour_chestplate"
                -> client.player.getItemBySlot(EquipmentSlot.CHEST).copy();
            case "leg", "legs", "leggings", "armor_leggings", "armour_leggings"
                -> client.player.getItemBySlot(EquipmentSlot.LEGS).copy();
            case "feet", "boots", "armor_boots", "armour_boots"
                -> client.player.getItemBySlot(EquipmentSlot.FEET).copy();
            default -> ItemStack.EMPTY;
        };
    }

    private static boolean shiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    private static @NonNull String itemId(@NonNull ItemStack stack) {
        val key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? "minecraft:air" : key.toString();
    }

    private static boolean isType(@Nullable GuiComponent component, @NonNull String type) {
        return component != null && type.equalsIgnoreCase(component.type());
    }

    private static boolean isMedia(@Nullable GuiComponent component) {
        if (component == null) return false;
        String type = component.type().toLowerCase(java.util.Locale.ROOT);
        return type.equals("gif") || type.equals("animated-gif") || type.equals("video") || type.equals("mp4");
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static @NonNull String mapJson(@NonNull Map<String, String> values) {
        val result = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(entry.getKey())).append("\":\"")
                .append(escape(entry.getValue())).append('"');
        }
        return result.append('}').toString();
    }

    private static @NonNull String booleanMapJson(@NonNull Map<String, Boolean> values) {
        val result = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, Boolean> entry : values.entrySet()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(entry.getKey())).append("\":").append(entry.getValue());
        }
        return result.append('}').toString();
    }

    private static @NonNull String integerMapJson(@NonNull Map<String, Integer> values) {
        val result = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, Integer> entry : values.entrySet()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(entry.getKey())).append("\":").append(entry.getValue());
        }
        return result.append('}').toString();
    }

    private static @NonNull String stringListJson(@NonNull Iterable<String> values) {
        val result = new StringBuilder("[");
        int index = 0;
        for (String value : values) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(value)).append('"');
        }
        return result.append(']').toString();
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
