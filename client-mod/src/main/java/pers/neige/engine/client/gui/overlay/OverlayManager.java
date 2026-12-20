package pers.neige.engine.client.gui.overlay;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import lombok.Getter;
import lombok.NonNull;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import pers.neige.engine.client.platform.ClientAccess;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.NbtCompound;

/** Owns persistent HUD and world-bound GUI instances. */
@Getter
public final class OverlayManager {
    public static final @NonNull Identifier WORLD_LAYER_ID =
        Identifier.fromNamespaceAndPath("neigeengine", "world_overlays");
    public static final @NonNull Identifier HUD_LAYER_ID =
        Identifier.fromNamespaceAndPath("neigeengine", "hud_overlays");
    /** Alias for single-layer integrations. */
    @Deprecated
    public static final @NonNull Identifier LAYER_ID = HUD_LAYER_ID;
    private final @NonNull Map<String, OverlayInstance> overlays = new ConcurrentHashMap<>();
    private final @NonNull HealthBars healthBars = new HealthBars();
    /** Session tombstones prevent a delayed retry from reopening a closed overlay. */
    private final @NonNull Map<String, String> closedSessions = new ConcurrentHashMap<>();
    private final @NonNull Deque<String> lifecycle = new ArrayDeque<>();

    public void registerLayer(@NonNull RegisterGuiLayersEvent event) {
        ClientAccess.overlays(event, this);
    }

    public void tick(ClientTickEvent.@NonNull Post event) {
        healthBars.tick();
        for (var iterator = overlays.entrySet().iterator(); iterator.hasNext();) {
            val entry = iterator.next();
            val overlay = entry.getValue();
            overlay.tick();
            if (overlay.isExpired()) {
                recordLifecycle("expired:" + entry.getKey() + ":ticks=" + overlay.ticks());
                close(entry.getKey(), overlay.sessionId());
            }
        }
    }

    public void open(@NonNull String type, @NonNull GuiData data) {
        val closedSession = closedSessions.get(data.id());
        if (!data.sessionId().isBlank() && data.sessionId().equals(closedSession)) {
            recordLifecycle("open-ignored-closed:" + data.id());
            return;
        }
        if (!data.sessionId().isBlank()) closedSessions.remove(data.id());
        val existing = overlays.get(data.id());
        if (existing != null && !data.sessionId().isBlank() && existing.sessionMatches(data.sessionId())) {
            recordLifecycle("open-ignored:" + data.id());
            return;
        }
        recordLifecycle("open:" + data.id() + ":" + type);
        val holder = new OverlayInstance[1];
        val next = new OverlayInstance(type, data, NeigeEngineMod.actions(),
            () -> {
                if (holder[0] != null) close(holder[0].guiId(), holder[0].sessionId());
            });
        holder[0] = next;
        val previous = overlays.put(next.guiId(), next);
        if (previous != null) {
            recordLifecycle("replace:" + next.guiId());
            if (!previous.sessionId().isBlank()) {
                closedSessions.put(next.guiId(), previous.sessionId());
            }
            previous.close();
        }
        next.open();
    }

    public void update(@NonNull String id, @NonNull NbtCompound data) {
        val overlay = overlays.get(id);
        if (overlay != null && overlay.sessionMatches(data.getString("session", ""))) {
            overlay.updateVariables(data);
        }
    }

    public boolean isCurrent(@NonNull OverlayInstance overlay) {
        return overlays.get(overlay.guiId()) == overlay;
    }

    public void close(@NonNull String id, @NonNull String sessionId) {
        val overlay = overlays.get(id);
        if (overlay == null || !overlay.sessionMatches(sessionId)) {
            recordLifecycle("close-ignored:" + id + ":" + sessionHash(sessionId));
            return;
        }
        recordLifecycle("close:" + id);
        overlays.remove(id, overlay);
        if (!sessionId.isBlank()) closedSessions.put(id, sessionId);
        overlay.close();
    }

    public void close(@NonNull String id) {
        close(id, "");
    }

    public boolean contains(@NonNull String id) {
        return overlays.containsKey(id);
    }

    public void closeWorld() {
        healthBars.release();
        overlays.forEach((id, overlay) -> {
            if ("world".equals(overlay.overlayType())) close(id, overlay.sessionId());
        });
    }

    public void clear() {
        healthBars.load(null);
        if (!overlays.isEmpty()) recordLifecycle("clear:" + overlays.size());
        overlays.forEach((id, overlay) -> {
            if (overlays.remove(id, overlay)) overlay.close();
        });
        closedSessions.clear();
    }

    public @NonNull String stateJson() {
        val result = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, OverlayInstance> entry : overlays.entrySet()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(entry.getKey())).append("\":")
                .append(entry.getValue().stateJson());
        }
        if (index > 0) result.append(',');
        result.append("\"_lifecycle\":").append(listJson()).append('}');
        return result.toString();
    }

    private synchronized void recordLifecycle(@NonNull String value) {
        while (lifecycle.size() >= 32) lifecycle.removeFirst();
        lifecycle.addLast(value);
    }

    private static @NonNull String sessionHash(@Nullable String session) {
        return session == null || session.isBlank() ? "" : Integer.toHexString(session.hashCode());
    }

    private synchronized @NonNull String listJson() {
        val result = new StringBuilder("[");
        int index = 0;
        for (String value : lifecycle) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(value)).append('"');
        }
        return result.append(']').toString();
    }

    public void render(@NonNull GuiGraphicsExtractor graphics, float partial,
                        @NonNull String type) {
        NeigeEngineMod.mapHud().render(graphics, partial, "hud".equals(type));
        healthBars.render(graphics, partial, type);
        for (val overlay : new ArrayList<>(overlays.values())) {
            if (type.equals(overlay.overlayType())) {
                overlay.render(graphics, partial);
            }
        }
    }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

}
