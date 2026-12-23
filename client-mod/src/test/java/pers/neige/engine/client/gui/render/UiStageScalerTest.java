package pers.neige.engine.client.gui.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class UiStageScalerTest {
    @Test
    void resolvesPhysicalScaleSpecsAccurately() {
        // 1280x720 against 960x540 design stage => 4/3 physical pixels per design unit.
        assertEquals(1280.0F / 960.0F, UiStageScaler.resolvePhysicalScale("fit-960x540", 1280, 720, 2.0F), 0.0001F);
        assertEquals(1280.0F / 960.0F, UiStageScaler.resolvePhysicalScale("fit", 1280, 720, 2.0F), 0.0001F);

        // Ultrawide 2560x1361 constrains by height (1361 / 540).
        assertEquals(1361.0F / 540.0F, UiStageScaler.resolvePhysicalScale("fit-960x540", 2560, 1361, 3.0F), 0.0001F);

        // Custom reference resolution.
        assertEquals(0.0625F, UiStageScaler.resolvePhysicalScale("fit-8192x4096", 512, 432, 2.0F), 0.0001F);
        assertEquals(1920.0F / 1280.0F, UiStageScaler.resolvePhysicalScale("fit-1280x720", 1920, 1080, 3.0F), 0.0001F);

        // Numeric multiplier scales relative to guiScale.
        assertEquals(3.0F, UiStageScaler.resolvePhysicalScale("1.5", 1280, 720, 2.0F), 0.0001F);

        // Blank or invalid specs fall back to guiScale.
        assertEquals(2.0F, UiStageScaler.resolvePhysicalScale("", 1280, 720, 2.0F), 0.0001F);
        assertEquals(2.0F, UiStageScaler.resolvePhysicalScale("invalid", 1280, 720, 2.0F), 0.0001F);
    }

    @Test
    void localAndScreenCoordinateTransformsAreInverses() {
        // 2560x1361 framebuffer, guiScale=3, 960x540 stage.
        float fbW = 2560.0F;
        float fbH = 1361.0F;
        float guiScale = 3.0F;
        float physScale = Math.min(fbW / 960.0F, fbH / 540.0F);
        float invGui = 1.0F / guiScale;
        float originX = (fbW - 960.0F * physScale) * 0.5F * invGui;
        float originY = (fbH - 540.0F * physScale) * 0.5F * invGui;
        UiStageScaler scaler = new UiStageScaler(960.0F, 540.0F, physScale, guiScale, physScale * invGui, originX, originY);

        float screenX = scaler.toScreenGuiX(480.0F);
        float screenY = scaler.toScreenGuiY(270.0F);
        assertEquals(fbW * 0.5F * invGui, screenX, 0.01F);
        assertEquals(fbH * 0.5F * invGui, screenY, 0.01F);
        assertEquals(480.0, scaler.toLocalX(screenX), 0.01);
        assertEquals(270.0, scaler.toLocalY(screenY), 0.01);
    }
}
