package pers.neige.engine.client.effect.input;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.gui.GuiComponentTransform;

/** Keyboard actions share the script context but have no GUI or component tree. */
@RequiredArgsConstructor
public final class KeySession implements ClientGuiSession {
    private final @NonNull String revision;
    private final @NonNull Map<String, Object> global = new ConcurrentHashMap<>();
    private final @NonNull Map<String, Object> variables = new ConcurrentHashMap<>();
    private final @NonNull Map<String, String> local = new ConcurrentHashMap<>();
    @lombok.Getter private volatile @NonNull String lastEvent = "";

    public @NonNull String guiId() { return "keys"; }
    public @NonNull String sessionId() { return revision; }
    public @NonNull ScriptRuntime evaluatorRuntime() { return NeigeEngineMod.actions().runtime(); }
    public @NonNull Map<String, Object> evaluatorVariables() { return variables; }
    public @NonNull Map<String, Object> evaluatorGlobal() { return global; }
    public @NonNull Map<String, Object> evaluatorSections() { return Map.of(); }
    public @NonNull Map<String, Object> evaluatorSectionCache() { return Map.of(); }
    public @NonNull Map<String, String> clientVariablesSnapshot() { return Map.copyOf(local); }
    public void setClientVariable(@NonNull String key, @NonNull String value) {
        local.put(key, value);
        variables.put(key, value);
    }
    public @Nullable String resolveClientValue(@NonNull String key) { return local.get(key); }
    public void recordClientEvent(@NonNull String event) { lastEvent = event; }
    public void invalidateEvaluators() {}
    public @Nullable Object componentValue(@NonNull String id, @NonNull String key) { return null; }
    public @Nullable String componentValue(@NonNull String id, @NonNull String key, @NonNull String arg) { return null; }
    public @Nullable String guiValue(@NonNull String key, @NonNull String arg) { return null; }
    public @Nullable String originalValue(@NonNull String key, @NonNull String arg) { return null; }
    public boolean isComponentVisible(@NonNull String id) { return false; }
    public boolean isChecked(@NonNull String id) { return false; }
    public @Nullable GuiComponentTransform componentTransform(@NonNull String id) { return null; }
    private static @NonNull IllegalStateException noGui() { return new IllegalStateException("No GUI in key action"); }
    public void setComponentVisible(@NonNull String id, boolean visible) { throw noGui(); }
    public void setChecked(@NonNull String id, boolean checked) { throw noGui(); }
    public void setComponentTranslation(@NonNull String id, float x, float y) { throw noGui(); }
    public void setComponentScale(@NonNull String id, float x, float y) { throw noGui(); }
    public void setComponentRotation(@NonNull String id, float degrees) { throw noGui(); }
    public void setComponentAlpha(@NonNull String id, float alpha) { throw noGui(); }
    public void resetComponentTransform(@NonNull String id) { throw noGui(); }
    public void closeLocally() { throw noGui(); }
}
