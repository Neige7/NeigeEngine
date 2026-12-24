package pers.neige.engine.client.effect.camera;

import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.ClientEffects;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.CameraCommand;

/** Session-local control. Only the render camera is overridden, never the player or the saved options. */
public final class CameraDirector {
    private @NonNull CameraDraft draft = new CameraDraft();
    private long revision;
    private @Nullable DraftPrompt prompt;
    private boolean openPrompt, transferring;
    private @NonNull String fileResult = "";
    private @Nullable ClientLevel level;
    private @NonNull String id = "";
    private @NonNull String result = "";
    private boolean replaying;
    private @Nullable CameraTrack active;

    public void register(@NonNull net.neoforged.bus.api.IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) -> {
            if (active != null) active.angles(event);
        });
        bus.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) -> {
            if (active != null) active.fov(event);
        });
        CameraHooks.register(bus, () -> active);
    }

    public void play(@NonNull String name, @NonNull NbtCompound preset, @Nullable CameraCommand.Focus focus) {
        val track = new CameraTrack(preset, focus);
        checkLevel();
        active = track;
        id = name;
        replaying = false;
    }

    public void stop(@NonNull String name) {
        if ("*".equals(name)) draft.finish();
        else if (!name.equals(id)) return;
        active = null;
        id = "";
        replaying = false;
    }

    public void clear() {
        CameraMovement.clear();
        stop("*");
        draft = new CameraDraft();
        if (prompt != null && Minecraft.getInstance().gui.screen() == prompt) Minecraft.getInstance().gui.setScreen(null);
        prompt = null;
        fileResult = "";
        level = null;
        result = "";
    }

    private void checkLevel() {
        val current = Minecraft.getInstance().level;
        if (current != level) {
            clear();
            level = current;
        }
    }

    public boolean command(@NonNull NbtCompound presets, @NonNull String content, long ticks) {
        checkLevel();
        try {
            boolean accepted = level != null && execute(presets, CameraCommand.parse(content), ticks);
            if (accepted) revision++;
            result = accepted ? "ok" : "rejected";
            return accepted;
        } catch (IllegalArgumentException invalid) {
            result = "invalid";
            return false;
        }
    }

    private boolean execute(@NonNull NbtCompound presets, @NonNull CameraCommand command, long ticks) {
        if (command instanceof CameraCommand.Focus focus) {
            val preset = presets.getCompound(focus.preset());
            if (preset == null || !"camera".equals(preset.getString("type", "")) || missing(focus)) return false;
            play(focus.preset(), preset, focus);
            return true;
        }
        if (command instanceof CameraCommand.Mark mark) return capture(ticks, mark);
        if (command instanceof CameraCommand.Edit edit) return !replaying && draft.edit(edit);
        if (command instanceof CameraCommand.Remove remove) return !replaying && draft.remove(remove.tick());
        return switch ((CameraCommand.Control) command) {
            case RECORD -> !replaying && capture(ticks, null);
            case FINISH -> draft.finish();
            case PLAY -> {
                val data = draft.replay();
                if (data == null) yield false;
                play("@recording", data, null);
                replaying = true;
                yield true;
            }
            case STOP -> { stop("*"); yield true; }
            case CLEAR -> { stop("*"); draft.clear(); yield true; }
        };
    }

    private boolean capture(long ticks, @Nullable CameraCommand.Mark mark) {
        val mc = Minecraft.getInstance();
        val camera = mc.gameRenderer.mainCamera();
        if (!camera.isInitialized() || camera.entity() == null || camera.entity().level() != level) return false;
        val pos = camera.position();
        return draft.capture(new CameraPath.Pose(pos.x, pos.y, pos.z, camera.yRot(), camera.xRot(),
            camera.getRoll(), camera.getFov() / mc.options.fov().get()), ticks, mark);
    }

    private boolean missing(@NonNull CameraCommand.Focus focus) {
        if (focus.entity() == null) return false;
        val target = pers.neige.engine.client.platform.ClientAccess.entity(level, focus.entity());
        return target == null || !target.isAlive();
    }

    /** Only the local command tree may request a prompt. No network Action can approve it. */
    public int requestFile(boolean export, @NonNull String name) {
        checkLevel();
        if (prompt != null || transferring) {
            ClientEffects.message("请先完成当前的镜头草稿操作。");
            return 0;
        }
        if (!CameraDraftFiles.valid(name)) {
            fileResult = "invalid-name";
            ClientEffects.message("名称限 1 到 48 个英文字母、数字、下划线或短横线，不能用设备名。");
            return 0;
        }
        if (level == null || replaying || draft.recording() || export && draft.size() < 2) {
            fileResult = "unavailable";
            ClientEffects.message("请先结束录制并停止回放。导出需要至少两个关键帧。");
            return 0;
        }
        val version = revision;
        prompt = new DraftPrompt(export, name, accepted -> confirm(export, name, version, accepted));
        openPrompt = true;
        fileResult = "confirm";
        return 1;
    }

    private void confirm(boolean export, @NonNull String name, long version, boolean accepted) {
        val mc = Minecraft.getInstance();
        if (prompt == null || mc.gui.screen() != prompt) return;
        prompt = null;
        mc.gui.setScreen(null);
        if (!accepted || mc.level != level || revision != version) {
            fileResult = "cancelled";
            return;
        }
        val source = draft;
        val snapshot = export ? draft.replay() : null;
        val game = mc.gameDirectory.toPath();
        transferring = true;
        fileResult = "working";
        CompletableFuture.supplyAsync(() -> {
            try {
                if (!export) return CameraDraftFiles.load(game, name);
                CameraDraftFiles.export(game, name, snapshot);
                return null;
            } catch (IOException error) {
                throw new CompletionException(error);
            }
        }).whenCompleteAsync((loaded, error) -> {
            transferring = false;
            checkLevel();
            if (source != draft) return; // The world, connection or resource catalog changed.
            if (error != null) {
                val failure = error instanceof CompletionException ? error.getCause() : error;
                fileResult = failure instanceof FileAlreadyExistsException ? "exists"
                    : failure instanceof IllegalArgumentException ? "invalid" : export ? "write-error" : "read-error";
                ClientEffects.message(switch (fileResult) {
                    case "exists" -> "同名草稿已存在，请换一个名称。";
                    case "invalid" -> "镜头草稿格式或数值无效，已保留原稿。";
                    default -> "无法读写镜头草稿，请检查名称和本地资源目录。";
                });
            } else if (export) {
                fileResult = "exported";
                ClientEffects.message("已导出到 neige-engine/resources/camera-drafts/" + name + ".json");
            } else if (revision != version) {
                fileResult = "changed";
                ClientEffects.message("载入期间镜头已变化，已保留当前草稿。");
            } else {
                draft = loaded;
                fileResult = "loaded";
                ClientEffects.message("已载入 " + name + "，共 " + draft.size() + " 个关键帧。");
            }
        }, mc::execute);
    }

    private static final class DraftPrompt extends ConfirmScreen {
        DraftPrompt(boolean export, @NonNull String name, @NonNull BooleanConsumer confirm) {
            super(confirm, Component.literal((export ? "导出镜头草稿 " : "载入镜头草稿 ") + name + ".json"),
                Component.literal(export ? "仅在本地资源目录创建新文件，不覆盖同名文件。"
                    : "成功载入会替换当前草稿。请确认世界坐标适用。"));
        }
    }

    public void tick() {
        checkLevel();
        if (prompt != null) {
            val gui = Minecraft.getInstance().gui;
            if (openPrompt && gui.screen() == null) gui.setScreen(prompt);
            openPrompt = false;
            if (gui.screen() != prompt) {
                prompt = null;
                fileResult = "cancelled";
            }
        }
        if (active == null) return;
        boolean lost = active.focus != null && missing(active.focus);
        if (lost || active.tick()) {
            stop(id);
            result = lost ? "target-lost" : "finished";
        }
    }

    public @Nullable CameraPath.Pose pose(@NonNull Camera camera, float delta) {
        return active == null || camera.entity() == null || camera.entity().level() != level
            ? null : active.pose(camera, delta);
    }

    public void state(@NonNull JsonObject data) {
        data.addProperty("camera", id);
        if (active != null) {
            data.addProperty("angles", active.angleSamples);
            data.addProperty("fov-samples", active.fovSamples);
            data.addProperty("roll", active.lastRoll);
            data.addProperty("fov", active.lastFov);
        }
        val state = new JsonObject();
        state.addProperty("last-result", result);
        state.addProperty("file-result", fileResult);
        state.addProperty("recording", draft.recording());
        state.addProperty("points", draft.size());
        state.addProperty("last-tick", draft.lastTick());
        state.addProperty("playing", replaying);
        state.addProperty("elapsed", active == null ? 0 : active.age);
        val focus = active == null ? null : active.focus;
        state.addProperty("focus", focus == null ? "" : focus.entity() == null ? "world" : "entity");
        state.addProperty("focus-samples", active == null ? 0 : active.focusSamples);
        if (focus != null) {
            state.addProperty("target-x", active.targetX);
            state.addProperty("target-y", active.targetY);
            state.addProperty("target-z", active.targetZ);
        }
        data.add("camera-editor", state);
    }
}
