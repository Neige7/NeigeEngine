package pers.neige.engine.client.gui.component;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.render.UiTextureSpec;

/**
 * Declarative transparent-slot visual configuration parsed from GUI {@code sections.ui-slots}.
 * Keeps slot tile textures, hover focus transition timing, and outside-drop behavior generic.
 */
@Getter
public final class UiSlotStyle {
    private final @Nullable Identifier emptyTexture;
    private final @Nullable Identifier filledTexture;
    private final @Nullable Identifier focusTexture;
    private final @Nullable Identifier selectedTexture;
    private final long focusDurationMs;
    private final @NonNull String selectedVar;
    private final @NonNull Map<String, Identifier> prefixEmpty = new LinkedHashMap<>();
    private final @NonNull Map<String, Identifier> prefixFilled = new LinkedHashMap<>();
    private final boolean dropOnOutside;
    private final @NonNull String dropCommand;
    private final @NonNull String clickSound;
    private final @NonNull String hoverSound;
    private final long hoverSoundCooldownMs;
    private final long clickSoundCooldownMs;

    public UiSlotStyle(@NonNull Map<String, Object> config) {
        this.emptyTexture = UiTextureSpec.parseTextureId(str(config.get("empty-texture")));
        this.filledTexture = UiTextureSpec.parseTextureId(str(config.get("filled-texture")));
        this.focusTexture = UiTextureSpec.parseTextureId(str(config.get("focus-texture")));
        this.selectedTexture = UiTextureSpec.parseTextureId(str(config.get("selected-texture")));
        this.focusDurationMs = Math.max(1L, lng(config.get("focus-duration-ms"), 110L));
        this.selectedVar = str(config.get("selected-var"));
        this.dropOnOutside = bool(config.get("drop-on-outside"), false);
        this.dropCommand = str(config.get("drop-command"));
        this.clickSound = str(config.get("click-sound"));
        this.hoverSound = str(config.get("hover-sound"));
        this.hoverSoundCooldownMs = Math.max(0L, lng(config.get("hover-sound-cooldown-ms"), 70L));
        this.clickSoundCooldownMs = Math.max(0L, lng(config.get("click-sound-cooldown-ms"), 120L));
        if (config.get("groups") instanceof Map<?, ?> groups) {
            for (Map.Entry<?, ?> e : groups.entrySet()) {
                if (!(e.getValue() instanceof Map<?, ?> grp)) continue;
                String prefix = String.valueOf(e.getKey());
                Identifier emp = UiTextureSpec.parseTextureId(str(grp.get("empty-texture")));
                Identifier fil = UiTextureSpec.parseTextureId(str(grp.get("filled-texture")));
                if (emp != null) prefixEmpty.put(prefix, emp);
                if (fil != null) prefixFilled.put(prefix, fil);
            }
        }
    }

    public @Nullable Identifier emptyTextureFor(@NonNull String componentId) {
        return textureFor(componentId, prefixEmpty, emptyTexture);
    }

    public @Nullable Identifier filledTextureFor(@NonNull String componentId) {
        return textureFor(componentId, prefixFilled, filledTexture);
    }

    private static @Nullable Identifier textureFor(@NonNull String componentId, @NonNull Map<String, Identifier> textures,
                                                   @Nullable Identifier fallback) {
        int longest = -1;
        for (Map.Entry<String, Identifier> e : textures.entrySet()) {
            if (e.getKey().length() > longest && componentId.startsWith(e.getKey())) {
                longest = e.getKey().length();
                fallback = e.getValue();
            }
        }
        return fallback;
    }

    private static @NonNull String str(@Nullable Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static long lng(@Nullable Object o, long fallback) {
        if (o instanceof Number n) return n.longValue();
        if (o == null) return fallback;
        try { return Math.round(Double.parseDouble(String.valueOf(o).trim())); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static boolean bool(@Nullable Object o, boolean fallback) {
        if (o instanceof Boolean b) return b;
        return o == null ? fallback : Boolean.parseBoolean(String.valueOf(o).trim());
    }
}
