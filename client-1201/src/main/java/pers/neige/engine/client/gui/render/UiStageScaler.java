package pers.neige.engine.client.gui.render;

import com.mojang.blaze3d.platform.Window;
import java.util.Locale;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;

/**
 * Physical-pixel stage scaler that decouples adaptive GUI/HUD layouts from Minecraft's
 * integer {@code guiScale}. Maps a virtual design stage (e.g. 960x540) cleanly onto
 * the framebuffer and provides exact inverse mapping for pointer coordinates.
 */
public record UiStageScaler(
    float designWidth,
    float designHeight,
    float physicalScale,
    float guiScale,
    float logicalScale,
    float logicalOriginX,
    float logicalOriginY
) {
    /** Fits a design stage centered inside the physical framebuffer without distortion. */
    public static @NonNull UiStageScaler fit(float designWidth, float designHeight) {
        Window window = Minecraft.getInstance().getWindow();
        float fbW = Math.max(1.0F, window.getWidth());
        float fbH = Math.max(1.0F, window.getHeight());
        float guiScale = Math.max(1.0F, (float) window.getGuiScale());
        float dw = Math.max(1.0F, designWidth);
        float dh = Math.max(1.0F, designHeight);
        float physScale = Math.max(0.1F, Math.min(fbW / dw, fbH / dh));
        float invGui = 1.0F / guiScale;
        float physOriginX = (fbW - dw * physScale) * 0.5F;
        float physOriginY = (fbH - dh * physScale) * 0.5F;
        return new UiStageScaler(dw, dh, physScale, guiScale, physScale * invGui,
            physOriginX * invGui, physOriginY * invGui);
    }

    /** Anchors a HUD box in physical-pixel space using a reference design resolution. */
    public static @NonNull UiStageScaler anchor(@Nullable String anchorSpec, @Nullable String scaleSpec,
                                                float boxWidth, float boxHeight,
                                                float offsetX, float offsetY) {
        Window window = Minecraft.getInstance().getWindow();
        float fbW = Math.max(1.0F, window.getWidth());
        float fbH = Math.max(1.0F, window.getHeight());
        float guiScale = Math.max(1.0F, (float) window.getGuiScale());
        float physScale = resolvePhysicalScale(scaleSpec, fbW, fbH, guiScale);
        float invGui = 1.0F / guiScale;
        float scaledW = Math.max(1.0F, boxWidth) * physScale;
        float scaledH = Math.max(1.0F, boxHeight) * physScale;
        String anchor = anchorSpec == null ? "" : anchorSpec.trim().toLowerCase(Locale.ROOT);
        float physX = switch (anchor) {
            case "bottom-center", "top-center", "center" -> (fbW - scaledW) * 0.5F;
            case "bottom-right", "top-right", "right" -> fbW - scaledW;
            default -> 0.0F;
        } + offsetX * physScale;
        float physY = switch (anchor) {
            case "bottom-center", "bottom-left", "bottom-right", "bottom" -> fbH - scaledH;
            case "center", "left", "right" -> (fbH - scaledH) * 0.5F;
            default -> 0.0F;
        } + offsetY * physScale;
        return new UiStageScaler(boxWidth, boxHeight, physScale, guiScale, physScale * invGui,
            physX * invGui, physY * invGui);
    }

    /** Anchors a 960x540 virtual stage by a corner (e.g. bottom-right for compact HUD widgets). */
    public static @NonNull UiStageScaler cornerStage(float designWidth, float designHeight,
                                                     boolean alignRight, boolean alignBottom) {
        Window window = Minecraft.getInstance().getWindow();
        float fbW = Math.max(1.0F, window.getWidth());
        float fbH = Math.max(1.0F, window.getHeight());
        float guiScale = Math.max(1.0F, (float) window.getGuiScale());
        float dw = Math.max(1.0F, designWidth);
        float dh = Math.max(1.0F, designHeight);
        float physScale = Math.max(0.25F, Math.min(fbW / dw, fbH / dh));
        float invGui = 1.0F / guiScale;
        float physX = alignRight ? (fbW - dw * physScale) : 0.0F;
        float physY = alignBottom ? (fbH - dh * physScale) : 0.0F;
        return new UiStageScaler(dw, dh, physScale, guiScale, physScale * invGui,
            physX * invGui, physY * invGui);
    }

    public static float resolvePhysicalScale(@Nullable String raw, float fbW, float fbH, float guiScale) {
        if (raw == null || raw.isBlank()) return guiScale;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.equals("fit-960x540") || trimmed.equals("fit")) {
            return Math.max(0.25F, Math.min(fbW / 960.0F, fbH / 540.0F));
        }
        if (trimmed.startsWith("fit-")) {
            int sep = trimmed.indexOf('x', 4);
            if (sep > 4 && sep < trimmed.length() - 1) {
                try {
                    float refW = Float.parseFloat(trimmed.substring(4, sep));
                    float refH = Float.parseFloat(trimmed.substring(sep + 1));
                    if (refW > 1.0F && refH > 1.0F) {
                        return Math.max(0.25F, Math.min(fbW / refW, fbH / refH));
                    }
                } catch (NumberFormatException ignored) {
                    // Fall through to default.
                }
            }
        }
        try {
            float numeric = Float.parseFloat(trimmed);
            if (numeric > 0.05F && Float.isFinite(numeric)) return numeric * guiScale;
        } catch (NumberFormatException ignored) {
            // Fall through to default.
        }
        return guiScale;
    }

    public void apply(@NonNull GuiGraphicsExtractor graphics) {
        graphics.pose().translate(logicalOriginX, logicalOriginY);
        graphics.pose().scale(logicalScale, logicalScale);
    }

    public double toLocalX(double screenGuiX) {
        return (screenGuiX - logicalOriginX) / logicalScale;
    }

    public double toLocalY(double screenGuiY) {
        return (screenGuiY - logicalOriginY) / logicalScale;
    }

    public float toScreenGuiX(float localX) {
        return logicalOriginX + localX * logicalScale;
    }

    public float toScreenGuiY(float localY) {
        return logicalOriginY + localY * logicalScale;
    }
}
