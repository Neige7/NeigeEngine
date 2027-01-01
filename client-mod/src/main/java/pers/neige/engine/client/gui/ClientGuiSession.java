package pers.neige.engine.client.gui;

import java.util.Map;
import lombok.NonNull;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.common.nbt.ItemNodeQuery;
import org.jetbrains.annotations.Nullable;

/** Shared runtime contract for screen, HUD and world-bound GUI sessions. */
public interface ClientGuiSession {
    @NonNull String guiId();

    @NonNull String sessionId();

    @NonNull ScriptRuntime evaluatorRuntime();

    @NonNull Map<String, Object> evaluatorVariables();

    @NonNull Map<String, Object> evaluatorGlobal();

    @NonNull Map<String, Object> evaluatorSections();

    @NonNull Map<String, Object> evaluatorSectionCache();

    /** No inventory fallback. Only the active tooltip can supply display text. */
    default @Nullable String tooltipValue(@NonNull ItemNodeQuery query) { return null; }

    /** True when the renderer supplied the built-in tooltip variables. */
    default boolean hasTooltipVariables() { return false; }

    @Nullable Object componentValue(@NonNull String componentId, @NonNull String key);

    @Nullable String componentValue(@NonNull String componentId, @NonNull String key, @NonNull String argument);

    @Nullable String guiValue(@NonNull String key, @NonNull String argument);

    @Nullable String originalValue(@NonNull String key, @NonNull String argument);

    @NonNull Map<String, String> clientVariablesSnapshot();

    void setClientVariable(@NonNull String key, @NonNull String value);

    void invalidateEvaluators();

    @Nullable String resolveClientValue(@NonNull String key);

    void setComponentVisible(@NonNull String componentId, boolean visible);

    boolean isComponentVisible(@NonNull String componentId);

    boolean isChecked(@NonNull String componentId);

    void setChecked(@NonNull String componentId, boolean checked);

    default boolean setInput(@NonNull String componentId, @NonNull String value) { return false; }

    void setComponentTranslation(@NonNull String componentId, float x, float y);

    void setComponentScale(@NonNull String componentId, float x, float y);

    void setComponentRotation(@NonNull String componentId, float degrees);

    void setComponentAlpha(@NonNull String componentId, float alpha);

    void resetComponentTransform(@NonNull String componentId);

    @Nullable GuiComponentTransform componentTransform(@NonNull String componentId);

    void recordClientEvent(@NonNull String event);

    void closeLocally();
}
