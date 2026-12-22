package pers.neige.engine.client.action;

import java.util.Map;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import pers.neige.engine.client.platform.ClientAccess;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.gui.sound.ClientUiSound;
import lombok.val;
import org.jetbrains.annotations.Nullable;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class ActionApi {
    private final @NonNull ClientGuiSession screen;
    private final @Nullable ActionScope scope;

    public boolean setVariable(@NonNull String key, @NonNull String value) {
        session().setClientVariable(key, value);
        return true;
    }

    @Nullable
    public String getVariable(@NonNull String key) {
        return session().resolveClientValue(key);
    }

    @NonNull
    public Map<String, String> variables() {
        return session().clientVariablesSnapshot();
    }

    public boolean toggle(@NonNull String key) {
        return setVariable(key, Boolean.toString(!Boolean.parseBoolean(getVariable(key))));
    }

    public boolean setVisible(@NonNull String componentId, boolean visible) {
        session().setComponentVisible(componentId, visible);
        return true;
    }

    public boolean isVisible(@NonNull String componentId) {
        return session().isComponentVisible(componentId);
    }

    public boolean setChecked(@NonNull String componentId, boolean checked) {
        session().setChecked(componentId, checked);
        return true;
    }

    public boolean isChecked(@NonNull String componentId) {
        return session().isChecked(componentId);
    }

    public @Nullable String getInput(@NonNull String componentId) {
        return session().guiValue("input", componentId);
    }

    public boolean setInput(@NonNull String componentId, @NonNull String value) {
        return session().setInput(componentId, value);
    }

    public boolean setTranslation(@NonNull String componentId, float x, float y) {
        session().setComponentTranslation(componentId, x, y);
        return true;
    }

    public boolean setScale(@NonNull String componentId, float x, float y) {
        session().setComponentScale(componentId, x, y);
        return true;
    }

    public boolean setRotation(@NonNull String componentId, float degrees) {
        session().setComponentRotation(componentId, degrees);
        return true;
    }

    public boolean setAlpha(@NonNull String componentId, float alpha) {
        session().setComponentAlpha(componentId, alpha);
        return true;
    }

    public boolean resetTransform(@NonNull String componentId) {
        session().resetComponentTransform(componentId);
        return true;
    }

    public boolean playSound(@NonNull String soundId) {
        return ClientUiSound.play(soundId, 1.0F, 1.0F, 0L);
    }

    public boolean playSound(@NonNull String soundId, float volume, float pitch, long cooldownMs) {
        return ClientUiSound.play(soundId, volume, pitch, cooldownMs);
    }

    @NonNull
    public PostPromise post(@NonNull String channel, @Nullable Object input) {
        val values = input instanceof Map<?, ?> map ? toMap(map) : Map.<String, Object>of();
        return new PostPromise(pers.neige.engine.client.NeigeEngineMod.post(session(), channel, values), session(), scope);
    }

    @NonNull
    private static Map<String, Object> toMap(@NonNull Map<?, ?> source) {
        val result = new java.util.LinkedHashMap<String, Object>();
        for (Map.Entry<?, ?> entry : source.entrySet()) result.put(String.valueOf(entry.getKey()), entry.getValue());
        return result;
    }

    public boolean record(@NonNull String marker) {
        session().recordClientEvent(marker);
        return true;
    }

    public boolean close() {
        session().closeLocally();
        return true;
    }

    @NonNull
    private ClientGuiSession session() {
        if (scope != null && scope.isCancelled()) throw new java.util.concurrent.CancellationException("Event ended");
        try {
            if (ClientAccess.screen() instanceof ClientGuiSession current
                && current.guiId().equals(screen.guiId()) && current.sessionId().equals(screen.sessionId())) return current;
        } catch (Throwable ignored) {
            // Unit tests and early client startup do not have a Minecraft screen.
        }
        return screen;
    }
}
