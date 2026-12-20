package pers.neige.engine.client.effect.voice;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.VoicePacket;

/** Physical keyboard polling and native, negative-by-default consent. No command or action grants permission. */
public final class LocalVoice {
    private @Nullable VoiceSession session;
    private @Nullable ClientLevel level;
    private @NonNull String revision = "";
    private final @NonNull List<String> groups = new ArrayList<>();
    private int selected;
    private boolean simulated, enabled, joinHeld, micHeld, switchHeld, waitForRelease;

    public void configure(@NonNull String revision, boolean available, @Nullable NbtCompound choices) {
        clear();
        this.revision = revision;
        enabled = available;
        simulated = ModList.get().isLoaded("agenttestclient");
        if (!enabled) return;
        updateGroups(choices);
        level = Minecraft.getInstance().level;
        session = new VoiceSession(simulated ? new VoiceSession.Synthetic() : new VoiceLines(), this::send);
        joinHeld = micHeld = switchHeld = waitForRelease = true;
        if (!simulated) message("语音默认关闭。按 Ctrl+Alt+J 查看收听授权，麦克风需单独授权。"
            + (groups.size() > 1 ? "当前选择附近语音，按 Ctrl+Alt+H 切换频道并退出当前语音。" : ""));
    }

    public void updateGroups(@Nullable NbtCompound choices) {
        if (!enabled) return;
        val previous = groups.isEmpty() ? "" : groups.get(selected);
        groups.clear();
        groups.add("");
        if (choices != null) {
            for (val name : choices.values().keySet()) {
                if (groups.size() > 32) break;
                if (VoicePacket.validGroup(name) && choices.getBoolean(name, false)) groups.add(name);
            }
        }
        selected = groups.indexOf(previous);
        if (selected >= 0) return;
        selected = 0;
        waitForRelease = true;
        if (session != null && session.open()) {
            session.revoke();
            if (!simulated) message("当前频道已不可用，已关闭语音。");
        }
    }

    public void clear() {
        if (session != null) session.close(false);
        session = null;
        enabled = false;
        revision = "";
        groups.clear();
        selected = 0;
        level = null;
    }

    private void send(@NonNull VoicePacket packet) {
        val connection = Minecraft.getInstance().getConnection();
        if (connection == null) throw new IllegalStateException("Voice disconnected");
        connection.send(new ServerboundCustomPayloadPacket(new GuiActionPayload("voice", revision, packet.encode())));
    }

    public void receive(@NonNull String id, @NonNull byte[] bytes) {
        if (session == null || !revision.equals(id) || Minecraft.getInstance().level != level) return;
        boolean open = session.open();
        boolean joined = session.joined();
        session.receive(bytes, System.nanoTime());
        if (!simulated && !joined && session.joined()) message("已加入" + label() + "，麦克风保持关闭。按 Ctrl+Alt+M 单独授权。");
        if (!simulated && open && !session.open()) message("voice-denied".equals(session.error())
            ? "频道不可用、人数已满或权限不足，已关闭语音。" : "语音输出设备异常，已退出语音。");
    }

    private @NonNull String label() {
        return selected == 0 ? "附近语音" : "频道 " + groups.get(selected) + "（同一后端，不限距离与世界）";
    }

    private boolean next() {
        if (session == null || groups.size() <= 1) return false;
        session.close(true);
        selected = (selected + 1) % groups.size();
        waitForRelease = true;
        return true;
    }

    public void tick() {
        if (session == null) return;
        val mc = Minecraft.getInstance();
        if (mc.level != level || mc.getConnection() == null || mc.player == null) {
            session.close(mc.getConnection() != null);
            selected = 0;
            level = mc.level;
            return;
        }
        boolean open = session.open();
        session.expire(System.nanoTime());
        if (simulated) return;
        if (open && !session.open()) message("语音连接超时，已关闭设备。");
        if (!mc.isWindowActive() || mc.gui.screen() != null || mc.gui.overlay() != null) {
            session.release();
            joinHeld = micHeld = switchHeld = waitForRelease = true;
            return;
        }
        boolean chord = (InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL))
            && (InputConstants.isKeyDown(InputConstants.KEY_LALT) || InputConstants.isKeyDown(InputConstants.KEY_RALT));
        boolean join = chord && InputConstants.isKeyDown(InputConstants.KEY_J);
        boolean mic = chord && InputConstants.isKeyDown(InputConstants.KEY_M);
        boolean cycle = chord && InputConstants.isKeyDown(InputConstants.KEY_H);
        boolean talk = InputConstants.isKeyDown(InputConstants.KEY_V);
        if (cycle && !switchHeld && next()) {
            message("语音已关闭。当前选择" + label() + "。按 Ctrl+Alt+J 重新确认收听。");
        } else if (join && !joinHeld) {
            session.release();
            waitForRelease = true;
            if (session.open()) {
                session.close(true);
                message("已退出语音。");
            } else if (VoiceConsent.confirm("本次连接允许播放服务器转发的" + label() + "吗？不会启用麦克风。按 Ctrl+Alt+J 退出。")) {
                if (session.join(System.nanoTime(), groups.get(selected))) message("正在加入" + label() + "。");
                else message("无法打开语音输出设备。");
            }
        } else if (mic && !micHeld && session.joined()) {
            session.release();
            waitForRelease = true;
            if (!session.muted()) {
                session.microphone(false);
                message("已关闭麦克风。");
            } else if (VoiceConsent.confirm("允许本次连接在按住 V 时开启麦克风，将声音通过服务器发送到" + label() + "吗？松开 V 即停止，按 Ctrl+Alt+M 撤销。")) {
                if (session.microphone(true)) message("已允许按住 V 说话。松开停止，Ctrl+Alt+M 撤销。");
            }
        } else if (!talk || chord) {
            session.release();
            waitForRelease = talk;
        } else if (!waitForRelease && !session.muted()) {
            session.capture();
            if (session.muted()) message("无法打开麦克风，已关闭发送。");
        }
        joinHeld = join;
        micHeld = mic;
        switchHeld = cycle;
    }

    private static void message(@NonNull String value) {
        val player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal(value));
    }

    public boolean test(@NonNull String operation) {
        if (!simulated || session == null) return false;
        val connection = Minecraft.getInstance().getConnection();
        if (connection == null || !(connection.getConnection().getRemoteAddress() instanceof InetSocketAddress address)
            || address.getAddress() == null || !address.getAddress().isLoopbackAddress()) return false;
        return switch (operation) {
            case "next" -> next();
            case "join" -> session.join(System.nanoTime(), groups.get(selected));
            case "mute" -> session.microphone(false);
            case "unmute" -> session.microphone(true);
            case "send" -> {
                boolean sent = session.capture();
                session.release();
                yield sent;
            }
            case "burst" -> {
                int count = 0;
                for (int i = 0; i < 64; i++) if (session.capture()) count++;
                session.release();
                yield count == 64;
            }
            case "deny", "leave" -> { session.close(true); yield true; }
            default -> false;
        };
    }

    public @NonNull String state() {
        val data = session == null ? new JsonObject() : session.state();
        data.addProperty("enabled", enabled);
        data.addProperty("simulated", simulated);
        val visible = new JsonArray();
        for (val id : groups) if (!id.isEmpty()) visible.add(id);
        data.add("groups", visible);
        data.addProperty("selected", selected == 0 ? "nearby" : groups.get(selected));
        if (session == null) {
            data.addProperty("joined", false);
            data.addProperty("muted", true);
            data.addProperty("input-open", false);
            data.addProperty("output-open", false);
        }
        return data.toString();
    }
}
