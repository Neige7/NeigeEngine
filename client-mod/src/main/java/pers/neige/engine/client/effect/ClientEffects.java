package pers.neige.engine.client.effect;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLScancode;
import pers.neige.engine.client.effect.block.ClientBlockDig;
import pers.neige.engine.client.effect.camera.CameraDirector;
import pers.neige.engine.client.effect.camera.CameraImpact;
import pers.neige.engine.client.effect.camera.CameraPath;
import pers.neige.engine.client.effect.input.ClientEvents;
import pers.neige.engine.client.effect.input.KeyBindingScreen;
import pers.neige.engine.client.effect.input.KeyGestures;
import pers.neige.engine.client.effect.input.KeyProfile;
import pers.neige.engine.client.effect.input.KeySession;
import pers.neige.engine.client.effect.navigation.Navigation;
import pers.neige.engine.client.effect.screen.ClientEnvironment;
import pers.neige.engine.client.effect.screen.ScreenEffects;
import pers.neige.engine.client.effect.screen.EntityGlow;
import pers.neige.engine.client.effect.voice.LocalVoice;
import pers.neige.engine.client.effect.world.WorldEffects;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.client.map.MapHud;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockAnimationCommand;
import pers.neige.engine.common.network.EffectAnchor;
import pers.neige.engine.common.network.EnvironmentPreset;
import pers.neige.engine.common.network.NavigationCommand;
import pers.neige.engine.common.network.NavigationStyle;

public final class ClientEffects {
    private record Binding(@NonNull String id, @NonNull Action press, @NonNull Action release,
                           int threshold, @Nullable Action shortPress, @Nullable Action longPress) {}

    private @Nullable KeyGestures keys;
    private boolean openKeys;
    private final @NonNull Map<String, Binding> actionsById = new HashMap<>();
    private @Nullable ClientNegotiation link;
    private @Nullable KeyProfile profile;
    private @NonNull String lastRebind = "";
    private record Press(@NonNull Binding binding, @NonNull KeyGestures.Trigger trigger, long deadline) {}
    private final @NonNull Map<Integer, Press> held = new HashMap<>();
    private long ticks;
    private final @NonNull WorldEffects world = new WorldEffects();
    private final @NonNull ClientBlockDig digging = new ClientBlockDig();
    private final @NonNull LocalVoice voice = new LocalVoice();
    private final @NonNull Navigation navigation = new Navigation();
    private final @NonNull Map<String, NavigationStyle> navigations = new HashMap<>();
    private final @NonNull MapHud map = new MapHud();
    @Getter private final @NonNull ClientEnvironment environment = new ClientEnvironment();
    private final @NonNull ScreenEffects screenEffects = new ScreenEffects();
    private @NonNull NbtCompound presets = new NbtCompound();
    private @NonNull KeySession session = new KeySession("");
    private final @NonNull CameraDirector cameras = new CameraDirector();
    private final @NonNull ClientEvents events = new ClientEvents();
    private @NonNull String error = "";
    private long packRevision;
    private boolean focused;

    public void registerType(@NonNull String type, @NonNull EffectAsset.Factory factory) {
        world.register(type, factory);
    }

    public @NonNull Runnable registerType(@NonNull String type, @NonNull EffectAsset.Factory factory,
                                         @NonNull Consumer<? super EffectAsset> onRelease) {
        return world.register(type, factory, onRelease);
    }

    public boolean itemModel(@NonNull net.minecraft.client.renderer.item.ItemStackRenderState state,
                             @NonNull net.minecraft.world.item.ItemStack stack,
                             @NonNull net.minecraft.world.item.ItemDisplayContext display) {
        return world.items.replace(state, stack, display);
    }

    public @Nullable CameraPath.Pose cameraPose(@NonNull net.minecraft.client.Camera source, float delta) {
        return cameras.pose(source, delta);
    }

    public @NonNull MapHud mapHud() { return map; }

    public void registerLiving(@NonNull net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent event) {
        SceneHooks.living(event, world);
    }

    public void register(@NonNull ActionManager actions) {
        actions.registerSync("map", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return map.control(content) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        val bus = NeoForge.EVENT_BUS;
        bus.addListener(this::key);
        bus.addListener((InputEvent.MouseButton.Pre event) -> input(512 + event.getButton(), event.getAction(), event.getModifiers()));
        bus.addListener((ScreenEvent.Opening event) -> {
            if (event.getNewScreen() != null) releaseAll();
        });
        SceneHooks.register(this, world, navigation, environment, screenEffects);
        digging.register();
        bus.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() != Minecraft.getInstance().level) return;
            val chunk = (net.minecraft.world.level.chunk.LevelChunk) event.getChunk();
            world.unloadChunk(chunk);
            digging.unload(chunk);
        });
        cameras.register(bus);
        actions.registerSync("entity-glow", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return EntityGlow.command("@action", content) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        actions.registerSync("camera", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return cameras.command(presets, content, ticks) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        actions.registerSync("navigate", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return navigation.command(content) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        actions.registerSync("navigate-style", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return navigate(NavigationCommand.Styled.fromAction(content)) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        for (val name : java.util.List.of("attach-effect", "play-effect-at")) {
            actions.registerSync(name, (context, content) -> {
                if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
                val player = Minecraft.getInstance().player;
                if (player == null) return ActionResult.STOP;
                val anchor = EffectAnchor.parse(name, content, player.getUUID());
                return anchor != null && control("play-effect", anchor.id(), anchor.data()) ? ActionResult.SUCCESS : ActionResult.STOP;
            });
        }
        actions.registerSync("client-event", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            return events.control(content) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        actions.registerSync("block-animation", (context, content) -> {
            if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
            val level = Minecraft.getInstance().level;
            val command = BlockAnimationCommand.parse(content);
            if (level == null || command == null) return ActionResult.STOP;
            return control("block-animation", "effects", command.data(level.dimension().identifier().toString()))
                ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        for (val name : java.util.List.of("play-effect", "stop-effect", "animate-model", "entity-model", "costume", "block-model")) {
            actions.registerSync(name, (context, content) -> {
                if (context.screen() instanceof KeySession scope && scope != session) return ActionResult.STOP;
                val args = content.trim().split(" ", 2);
                val data = new NbtCompound();
                if ("entity-model".equals(name) || "costume".equals(name) || "block-model".equals(name)) {
                    val player = Minecraft.getInstance().player;
                    if (player == null) return ActionResult.STOP;
                    data.putString("target", player.getUUID().toString()).putString("command", content.trim());
                }
                if (args.length == 2) data.putString("clip", args[1].trim());
                return control(name, args[0], data) ? ActionResult.SUCCESS : ActionResult.STOP;
            });
        }
    }

    public void unloadWorld() {
        navigation.clear();
        digging.clear(false, false);
        world.stop("*");
        CameraImpact.reset();
        EntityGlow.stop("*");
        world.items.clearCostumes();
    }

    public void clear() {
        clear("disconnect");
    }

    private void clear(@NonNull String reason) {
        events.clear(reason);
        voice.clear();
        link = null;
        profile = null;
        lastRebind = "";
        actionsById.clear();
        NeigeEngineMod.actions().nodes().clearConfigured();
        digging.clear(true, reason.equals("reload"));
        world.clear();
        cameras.clear();
        EntityGlow.configure(null);
        CameraImpact.configure(null);
        navigation.clear();
        navigations.clear();
        map.clear();
        NeigeEngineMod.healthBars().load(null);
        environment.stop("*");
        screenEffects.stop("*");
        keys = null;
        openKeys = false;
        held.clear();
        presets = new NbtCompound();
        session = new KeySession("");
        error = "";
    }

    public @NonNull String voiceStateJson() { return voice.state(); }

    public boolean voiceTest(@NonNull String operation) { return voice.test(operation); }

    public void voicePacket(@NonNull String revision, @NonNull byte[] bytes) { voice.receive(revision, bytes); }

    public void receive(@NonNull String kind, @NonNull String id, @NonNull NbtCompound data) {
        val revision = data.getString("revision", "");
        if (revision.isBlank()) return;
        if ("client-link".equals(kind)) {
            if (link != null && revision.equals(link.revision)) return;
            clear("reload");
            link = new ClientNegotiation(data);
            return;
        }
        if (link == null || !link.revision.equals(revision)) return;
        if ("block-speed-snapshot".equals(kind) || "block-dig".equals(kind)) {
            if ("effects".equals(id) && session.sessionId().equals(data.get("revision").value())) {
                digging.receive(kind, revision, data);
            }
            return;
        }
        if ("block-model-snapshot".equals(kind)) {
            if ("effects".equals(id) && session.sessionId().equals(data.get("revision").value())) world.snapshot(data);
            return;
        }
        if ("client-status".equals(kind)) {
            if (!link.status.equals("ready")) link.status = data.getString("status", "rejected");
            return;
        }
        if ("map-data".equals(kind)) {
            if (session.sessionId().equals(revision)) map.load(data);
            return;
        }
        if ("voice-groups".equals(kind)) {
            if (session.sessionId().equals(revision)) voice.updateGroups(data.getCompound("voice-groups"));
            return;
        }
        if (kind.equals("map-image") || kind.equals("map-align") || kind.equals("map-align-result")) {
            if (session.sessionId().equals(revision)) map.message(kind, id, data);
            return;
        }
        if (!"effect-data".equals(kind)) {
            if (session.sessionId().equals(revision)) control(kind, id, data);
            return;
        }
        if (!link.status.equals("reported") || !"ready".equals(data.getString("status", ""))) return;
        link.status = "ready";
        session = new KeySession(revision);
        val manager = NeigeEngineMod.actions();
        try {
            manager.nodes().loadConfigured(data.getCompound("client-nodes"), manager.runtime());
        } catch (RuntimeException invalid) {
            error = "client-nodes:" + invalid.getClass().getSimpleName();
        }
        voice.configure(revision, data.getBoolean("voice-enabled", false), data.getCompound("voice-groups"));
        packRevision = NeigeEngineMod.resources().getPackRevision();
        val catalog = data.getCompound("presets");
        if (catalog != null) presets = catalog;
        EntityGlow.configure(catalog);
        try {
            CameraImpact.configure(catalog);
        } catch (IllegalArgumentException invalid) {
            error = "camera-impact:" + invalid.getClass().getSimpleName();
        }
        val styles = data.getCompound("navigations");
        if (styles != null && styles.values().size() <= NavigationStyle.MAX_ENTRIES) {
            for (val name : styles.values().keySet()) {
                val style = NavigationStyle.read(styles.getCompound(name));
                if (style != null && NavigationStyle.validId(name)) navigations.put(name, style);
            }
        }
        try {
            world.loadEntityModels(presets, data.getCompound("entity-models"), data.getCompound("model-entity-conditions"));
        } catch (IllegalArgumentException invalid) {
            error = "entity-models:" + invalid.getClass().getSimpleName();
        }
        val rules = data.getCompound("item-model-rules");
        world.items.load(world, presets, rules == null ? data.getCompound("item-models") : rules, rules != null);
        world.loadWeaponAnimations(data.getCompound("weapon-animations"), data.getCompound("weapon-actions"));
        map.load(data);
        NeigeEngineMod.healthBars().load(data.getCompound("health-bars"), data.getCompound("entity-conditions"));
        val bindings = data.getCompound("keys");
        if (bindings == null) return;
        val mc = Minecraft.getInstance();
        val server = mc.getCurrentServer();
        profile = new KeyProfile(mc.gameDirectory.toPath().resolve("neige-engine/keybindings"),
            server == null ? "" : server.ip, data.getString("key-profile", "default"), ClientEffects::validKey);
        for (val name : bindings.values().keySet()) {
            try {
                val key = bindings.getCompound(name);
                val steps = key.getList("sequence");
                val chord = key.getList("chord");
                val code = steps == null ? key.getString("key", "")
                    : steps.values().stream().map(tag -> tag.asString("")).collect(Collectors.joining(" "));
                val entry = new KeyProfile.Entry(code, key.getInt("modifiers", 0),
                    server != null && data.getBoolean("allow-remap", false) && key.getBoolean("remappable", false),
                    key.getString("display-name", name), key.getString("category", "NeigeEngine"),
                    chord == null ? List.of() : chord.values().stream().map(tag -> tag.asString("")).sorted().toList(),
                    key.getInt("sequence-ticks", 0));
                if (!profile.valid(entry, code) || !entry.chord().stream().allMatch(ClientEffects::validKey)
                    || steps != null && (entry.length() < 2 || entry.length() > 16 || entry.window() < 1)) {
                    throw new IllegalArgumentException("Invalid key binding");
                }
                val source = key.getCompound("actions");
                val client = source == null ? Map.<String, Object>of() : source.toJava();
                val actions = NeigeEngineMod.actions();
                actionsById.put(name, new Binding(name, actions.compile(client.get("press")), actions.compile(client.get("release")),
                    key.getInt("threshold-ticks", 10),
                    client.containsKey("short") ? actions.compile(client.get("short")) : null,
                    client.containsKey("long") ? actions.compile(client.get("long")) : null));
                profile.define(name, entry);
            } catch (RuntimeException failure) {
                error = "key:" + name + ":" + failure.getClass().getSimpleName();
            }
        }
        lastRebind = profile.load();
        rebuildKeys();
        events.load(data.getCompound("events"), NeigeEngineMod.actions(), session);
    }

    private static boolean validKey(@NonNull String code) {
        boolean mouse = code.startsWith("key.mouse.");
        if (!mouse && !code.startsWith("key.keyboard.") || code.length() > 64) return false;
        try {
            val key = InputConstants.getKey(code);
            return (mouse ? key.getValue() >= InputConstants.MOUSE_BUTTON_LEFT && key.getValue() <= InputConstants.MOUSE_BUTTON_8
                : key.getValue() > 0 && key.getValue() < SDLScancode.SDL_SCANCODE_COUNT) && code.equals(key.getName());
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private void rebuildKeys() {
        keys = new KeyGestures(profile, name -> InputConstants.getKey(name).getValue()
            + (name.startsWith("key.mouse.") ? 512 : 0));
    }

    public void registerCommands(@NonNull CommandDispatcher<CommandSourceStack> dispatcher) {
        val root = Commands.literal("keys").executes(context -> {
            message("/neigeengine keys open  ·  /neigeengine keys bind <ID> <键...>  ·  /neigeengine keys reset <ID>");
            if (profile == null) message("尚未收到按键配置。");
        else profile.bindings().forEach((id, entry) -> {
                message("[" + entry.category() + "] " + entry.name() + " (" + id + ") "
                    + profile.label(id) + (entry.editable() ? " 可修改" : " 固定"));
            });
            return 1;
        });
        root.then(Commands.literal("open").executes(ctx -> {
        if (profile == null || profile.bindings().isEmpty()) {
                message("当前服务器没有可显示的按键。");
                return 0;
            }
            openKeys = true;
            return 1;
        }));
        for (val operation : List.of("bind", "reset")) {
            val argument = Commands.argument("id", StringArgumentType.string()).suggests((ctx, builder) -> {
                if (profile == null) return builder.buildFuture();
        return SharedSuggestionProvider.suggest(profile.bindings().keySet().stream()
            .filter(id -> profile.bindings().get(id).editable()).map(StringArgumentType::escapeIfRequired), builder);
            });
            if (operation.equals("bind")) {
                argument.then(Commands.argument("key", StringArgumentType.greedyString()).executes(ctx ->
                    change(StringArgumentType.getString(ctx, "id"), StringArgumentType.getString(ctx, "key"))));
            } else argument.executes(ctx -> change(StringArgumentType.getString(ctx, "id"), null));
            root.then(Commands.literal(operation).then(argument));
        }
        val camera = Commands.literal("camera").executes(ctx -> {
            message("/neigeengine camera export <名称>  ·  /neigeengine camera load <名称>");
            return 1;
        });
        for (val operation : List.of("export", "load")) {
            camera.then(Commands.literal(operation).then(Commands.argument("name", StringArgumentType.greedyString())
                .executes(ctx -> cameras.requestFile("export".equals(operation), StringArgumentType.getString(ctx, "name")))));
        }
        dispatcher.register(Commands.literal("neigeengine").then(root).then(camera));
    }

    private int change(@NonNull String id, @Nullable String input) {
        val key = input == null ? null : Arrays.stream(input.trim().toLowerCase(java.util.Locale.ROOT).split("\\s+"))
            .map(step -> step.startsWith("key.") ? step : "key.keyboard." + step).collect(Collectors.joining(" "));
        message(bind(id, key));
        return "ok".equals(lastRebind) ? 1 : 0;
    }

    private @NonNull String bind(@NonNull String id, @Nullable String key) {
        lastRebind = profile == null ? "unavailable" : !held.isEmpty() ? "held" : profile.bind(id, key);
        if ("ok".equals(lastRebind)) rebuildKeys();
        return switch (lastRebind) {
            case "ok" -> id + " 已设置为 " + profile.label(id);
            case "fixed" -> "服务端已固定此按键。";
            case "held" -> "请先松开正在按住的功能键。";
            case "invalid" -> "按键无效，请核对键名、前置键和序列长度。";
            case "conflict" -> "该组合已被占用，系统也会保留其他功能的默认组合。";
            case "read-error", "write-error" -> "无法读写本地改键文件，已保留原有设置。";
            default -> "请用 /neigeengine keys 检查可用的按键 ID。";
        };
    }

    public static void message(@NonNull String text) {
        val player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal(text));
    }

    private boolean navigate(NavigationCommand.@Nullable Styled target) {
        if (target == null) return false;
        val style = navigations.get(target.style());
        return style != null && navigation.command(target.command(), target.style(), style, world, presets);
    }

    private boolean control(@NonNull String kind, @NonNull String id, @NonNull NbtCompound request) {
        try {
            if ("camera".equals(kind)) return cameras.command(presets, request.getString("command", ""), ticks);
            if ("navigate".equals(kind)) {
                if (request.contains("style")) return "effects".equals(id) && navigate(NavigationCommand.Styled.fromPacket(request));
                return navigation.command(request.getString("command", ""));
            }
            if ("client-event".equals(kind)) return events.control(request.getString("command", ""));
            if ("entity-model".equals(kind)) return world.model(presets, request);
            if ("weapon-action".equals(kind)) return "effects".equals(id) && world.weaponAction(request);
            if ("costume".equals(kind)) {
                val layer = pers.neige.engine.common.item.CostumeCommand.parse(request.getString("command", ""));
                return layer != null && world.items.costume(java.util.UUID.fromString(request.getString("target", "")), layer);
            }
            if ("block-model".equals(kind)) return world.block(presets, request.getString("command", ""));
            if ("block-animation".equals(kind)) return world.blockAnimation(request);
            if ("stop-effect".equals(kind)) {
                if (request.contains("instance")) {
                    return world.stop(id, java.util.UUID.fromString(request.getString("instance", "")));
                }
                EntityGlow.stop(id);
                CameraImpact.stop(id);
                cameras.stop(id);
                environment.stop(id);
                screenEffects.stop(id);
                world.stop(id);
                return true;
            }
            if ("animate-model".equals(kind)) return world.animate(id, request.getString("clip", ""));
            val preset = presets.getCompound(id);
            if (preset == null || Minecraft.getInstance().player == null) return false;
            if ("environment".equals(preset.getString("type", ""))) {
                return "play-effect".equals(kind) && !request.contains("target") && !request.contains("x")
                    && !request.contains("clip") && environment.play(id, EnvironmentPreset.parse(preset));
            }
            if ("camera".equals(preset.getString("type", ""))) {
                cameras.play(id, preset, null);
            } else if ("entity-glow".equals(preset.getString("type", ""))) {
                return EntityGlow.command(id, preset.getString("settings", ""));
            } else if ("animation-hold".equals(preset.getString("type",""))) {
                return "play-effect".equals(kind) && request.contains("target") && !request.contains("x")
                    && !request.contains("clip") && world.hold(id,java.util.UUID.fromString(request.getString("target","")),
                        preset.getInt("duration-ms",0));
            } else if ("camera-impact".equals(preset.getString("type", ""))) {
                return "play-effect".equals(kind) && !request.contains("target") && !request.contains("x")
                    && !request.contains("clip") && CameraImpact.play(id, preset);
            } else if ("screen".equals(preset.getString("type", ""))) {
                screenEffects.play(id, preset);
            } else world.play(id, presets, request, Math.clamp(preset.getInt("duration-ticks", 60), 1, 72000));
            return true;
        } catch (IOException | RuntimeException failure) {
            error = kind + ":" + id + ":" + failure.getClass().getSimpleName();
            java.util.logging.Logger.getLogger("NeigeEngine").warning("无法播放特效 " + error);
            return false;
        }
    }

    private void key(@NonNull InputEvent.Key event) {
        input(event.getKey(), event.getAction(), event.getModifiers());
    }

    /** An explicit local click, never an action parsed from remote text. */
    public boolean button(@NonNull String id) {
        val mc = Minecraft.getInstance();
        if (!mc.isSameThread() || keys == null || mc.player == null || mc.gui.overlay() != null || session.sessionId().isEmpty()) return false;
        val binding = actionsById.get(id);
        val trigger = keys.button(id);
        if (binding == null || trigger == null || held.values().stream().anyMatch(p -> p.binding.id().equals(id))) return false;
        val press = new Press(binding, trigger, ticks + binding.threshold);
        dispatch(press, true);
        dispatch(press, false);
        return true;
    }

    private void input(int key, int action, int modifiers) {
        if (keys == null || action == InputConstants.REPEAT) return;
        val minecraft = Minecraft.getInstance();
        boolean down = action == InputConstants.PRESS;
        if (minecraft.player == null || down && (minecraft.gui.screen() != null || minecraft.gui.overlay() != null)) return;
        if (down) {
            // 配置和网络协议沿用 Shift、Ctrl、Alt、Super 四位掩码，SDL 分左右键。
            int mods = ((modifiers & InputConstants.MOD_SHIFT) != 0 ? 1 : 0)
                | ((modifiers & InputConstants.MOD_CONTROL) != 0 ? 2 : 0)
                | ((modifiers & InputConstants.MOD_ALT) != 0 ? 4 : 0)
                | ((modifiers & InputConstants.MOD_SUPER) != 0 ? 8 : 0);
            val trigger = keys.press(key, mods, ticks);
            if (trigger == null) return;
            val binding = actionsById.get(trigger.id());
            val press = new Press(binding, trigger, ticks + binding.threshold);
            held.put(key, press);
            dispatch(press, true);
        } else {
            keys.release(key);
            if (held.isEmpty()) return;
            for (val code : List.copyOf(held.keySet())) {
                val press = held.get(code);
                if (press != null && press.trigger.releasedBy(key)) dispatch(held.remove(code), false);
            }
        }
    }

    private void releaseAll() {
        if (keys != null) keys.clear();
        if (held.isEmpty()) return;
        val presses = List.copyOf(held.values());
        held.clear();
        for (val press : presses) dispatch(press, false);
    }

    private void dispatch(@NonNull Press press, boolean down) {
        val binding = press.binding;
        val action = down ? "press" : "release";
        val data = new NbtCompound().putString("revision", session.sessionId()).putBoolean("down", down);
        NeigeEngineMod.queueClientAction(new GuiActionPayload("key-input", binding.id, NbtCodec.encode(data)),
            "keys", binding.id, action, session.sessionId());
        if (!down && ticks < press.deadline) execute(binding, "short", binding.shortPress);
        execute(binding, action, down ? binding.press : binding.release);
    }

    private void execute(@NonNull Binding binding, @NonNull String event, @Nullable Action action) {
        if (action != null) action.evalAsyncSafe(new ActionContext(session, binding.id, event, binding.id));
        events.fire("key-" + event, binding.id, binding.id);
    }

    public void tick() {
        val mc = Minecraft.getInstance();
        digging.tick(mc);
        voice.tick();
        if (link != null) link.tick();
        if (openKeys && profile != null) {
            openKeys = false;
            mc.gui.setScreen(new KeyBindingScreen(profile, this::bind));
        }
        if (mc.gui.screen() instanceof KeyBindingScreen page && !page.current(profile)) page.onClose();
        if (mc.gui.screen() != null || mc.gui.overlay() != null || focused && !mc.isWindowActive()) releaseAll();
        ticks++;
        if (keys != null) keys.expire(ticks);
        events.tick();
        world.items.tick(ticks / 20f);
        navigation.tick();
        environment.tick();
        screenEffects.tick();
        if (!held.isEmpty()) for (val press : List.copyOf(held.values())) {
            if (ticks != press.deadline || !held.containsValue(press)) continue;
            val binding = press.binding;
            execute(binding, "long", binding.longPress);
        }
        focused = mc.isWindowActive();
        cameras.tick();
        long revision = NeigeEngineMod.resources().getPackRevision();
        if (packRevision != revision) {
            map.refresh();
            NeigeEngineMod.healthBars().release();
            environment.refresh();
            screenEffects.refresh();
            EntityGlow.refresh();
            val failure = world.refresh();
            navigation.refresh(world, presets);
            world.items.refresh(world, presets);
            if (!failure.isEmpty()) error = failure;
            packRevision = revision;
        }
        map.tick();
        val failure = world.tick();
        if (!failure.isEmpty()) error = failure;
    }

    public @NonNull String stateJson() {
        val data = new JsonObject();
        data.addProperty("bindings", actionsById.size());
        data.addProperty("sequence-buffered", keys == null ? 0 : keys.buffered());
        data.addProperty("input-ticks", ticks);
        if (Minecraft.getInstance().gui.screen() instanceof KeyBindingScreen page) data.add("key-page", page.state());
        data.addProperty("client-nodes", NeigeEngineMod.actions().nodes().configuredCount());
        data.addProperty("link", link == null ? "offline" : link.status);
        data.addProperty("resource-version", link == null ? 0 : link.resourceVersion);
        data.addProperty("last-rebind", lastRebind);
        val keyList = new JsonObject();
        if (profile != null) profile.bindings().forEach((id, entry) -> keyList.addProperty(id, profile.current(id)));
        data.add("key-bindings", keyList);
        data.addProperty("held", held.size());
        data.addProperty("pack-revision", packRevision);
        data.addProperty("last-event", session.getLastEvent());
        data.add("events", events.state());
        data.addProperty("error", error);
        cameras.state(data);
        data.add("world", world.state());
        data.add("block-dig", digging.state());
        world.describeAssets(data);
        data.add("navigation", navigation.state());
        data.add("environment", environment.state());
        data.add("screen", screenEffects.state());
        data.add("entity-glow", EntityGlow.state());
        data.add("camera-impact", CameraImpact.state());
        data.add("animation-hold", world.holdState());
        data.add("items", world.items.state());
        data.add("map", map.state());
        data.add("health-bars", NeigeEngineMod.healthBars().state());
        return data.toString();
    }
}
