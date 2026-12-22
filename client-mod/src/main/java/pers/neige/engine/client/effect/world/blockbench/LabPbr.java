package pers.neige.engine.client.effect.world.blockbench;

/** LabPBR 1.3, ARGB in memory. The GPU receives RGBA, including data in the alpha channel. */
public final class LabPbr {
    public static final int FLAT = 0xff8080ff;
    public static final int MATTE = 0x00000a00;
    private LabPbr() {}

    public static int normal(int rgb, boolean directX, int occlusion, int height) {
        int green = rgb >>> 8 & 255;
        if (!directX) green = Math.min(255, 256 - green);
        return Math.max(1, height) << 24 | rgb & 0xff0000 | green << 8 | occlusion;
    }

    public static int mer(int rgb) {
        int metal = (rgb & 0x800000) != 0 ? 255 : 10;
        int emissive = Math.round((rgb >>> 8 & 255) * (254f / 255));
        int smoothness = Math.round(255 * (1 - (float) Math.sqrt((rgb & 255) / 255f)));
        return emissive << 24 | smoothness << 16 | metal << 8;
    }
}
