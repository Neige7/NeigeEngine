package pers.neige.engine.client.gui;

/** Client-side visual state changed by GUI actions. */
public record GuiComponentTransform(float x, float y, float scaleX, float scaleY,
                                    float rotation, float alpha) {
    public static final @lombok.NonNull GuiComponentTransform DEFAULT =
        new GuiComponentTransform(0F, 0F, 1F, 1F, 0F, 1F);

    public GuiComponentTransform {
        scaleX = Math.max(0.001F, scaleX);
        scaleY = Math.max(0.001F, scaleY);
        alpha = Math.max(0F, Math.min(1F, alpha));
    }

    public GuiComponentTransform withTranslation(float nextX, float nextY) {
        return new GuiComponentTransform(nextX, nextY, scaleX, scaleY, rotation, alpha);
    }

    public GuiComponentTransform withScale(float nextX, float nextY) {
        return new GuiComponentTransform(x, y, nextX, nextY, rotation, alpha);
    }

    public GuiComponentTransform withRotation(float nextRotation) {
        return new GuiComponentTransform(x, y, scaleX, scaleY, nextRotation, alpha);
    }

    public GuiComponentTransform withAlpha(float nextAlpha) {
        return new GuiComponentTransform(x, y, scaleX, scaleY, rotation, nextAlpha);
    }
}
