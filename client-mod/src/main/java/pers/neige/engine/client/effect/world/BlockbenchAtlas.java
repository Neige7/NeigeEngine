package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.BitSet;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import pers.neige.engine.client.effect.world.blockbench.TextureSheet;
import pers.neige.engine.client.effect.world.blockbench.TextureTimeline;

/** Client-thread allocation. Recycle names after the last lease so RenderType caches stay bounded. */
final class BlockbenchAtlas {
    private static final @NonNull BitSet SLOTS = new BitSet();
    private static int pixels;
    private final int slot, size;
    final @NonNull Identifier id;
    final @NonNull DynamicTexture original;
    final @NonNull java.util.Map<Integer, TextureSheet.Region> regions;

    BlockbenchAtlas(@NonNull TextureSheet sheet) throws IOException {
        regions = sheet.colorRegions();
        int area = sheet.width * sheet.height;
        boolean pbr = sheet.pbr && PbrTexture.available() && pixels + area * 3 <= 32 * 1024 * 1024;
        size = pbr ? area * 3 : area;
        slot = SLOTS.nextClearBit(0);
        if (pixels + size > 32 * 1024 * 1024 || slot >= 512) throw new IllegalArgumentException("atlas budget exceeded");
        id = Identifier.fromNamespaceAndPath("neigeengine", "runtime/blockbench/" + slot);
        val image = new NativeImage(NativeImage.Format.RGBA, sheet.width, sheet.height, true);
        DynamicTexture texture = null;
        try {
            for (val tile : sheet.images) {
                if (tile.png == null) {
                    image.fillRect(tile.x, tile.y, 1, 1, -1);
                    continue;
                }
                try (val source = NativeImage.read(tile.png)) {
                    if (source.getWidth() != tile.width || source.getHeight() != tile.sourceHeight) {
                        throw new IllegalArgumentException("unexpected PNG size");
                    }
                    if (tile.merColor != null) {
                        try (val base = NativeImage.read(tile.merColor.png)) {
                            compose(image, tile, base, source);
                        }
                    } else if (tile.timeline != null && tile.timeline.next() != null) {
                        compose(image, tile, source, null);
                    } else source.copyRect(image, 0, 0, tile.x, tile.y, tile.width, tile.height, false, false);
                } catch (IOException | RuntimeException failure) {
                    if (!sheet.skipMask(tile)) throw failure;
                    image.fillRect(tile.x, tile.y, tile.width, tile.height, 0);
                }
            }
            texture = pbr ? new PbrTexture(id, image, sheet) : new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        } catch (IOException | RuntimeException | Error failure) {
            if (texture == null) image.close();
            else texture.close();
            throw failure;
        }
        SLOTS.set(slot);
        original = texture;
        pixels += size;
    }

    private static void compose(@NonNull NativeImage target, TextureSheet.@NonNull Tile tile, @NonNull NativeImage base,
                                @org.jetbrains.annotations.Nullable NativeImage mer) {
        val clock = tile.timeline;
        for (int y = 0; y < tile.height; y++) {
            int row = y, other = y;
            float weight = 0;
            if (clock != null && clock.next() != null) {
                int tick = y / clock.height();
                row = clock.frames()[tick] * clock.height() + y % clock.height();
                other = clock.next()[tick] * clock.height() + y % clock.height();
                weight = clock.mix()[tick];
            }
            for (int x = 0; x < tile.width; x++) {
                int pixel = color(base, mer, x, row);
                if (weight != 0) pixel = TextureTimeline.blend(pixel, color(base, mer, x, other), weight);
                target.setPixel(tile.x + x, tile.y + y, pixel);
            }
        }
    }

    private static int color(@NonNull NativeImage base, @org.jetbrains.annotations.Nullable NativeImage mer, int x, int y) {
        int pixel = base.getPixel(x, y);
        if (mer == null) return pixel;
        int intensity = mer.getPixel(x, y % mer.getHeight()) >>> 8 & 255;
        return pixel & 0xFFFFFF | (pixel >>> 24) * intensity / 255 << 24;
    }

    void release() {
        Minecraft.getInstance().getTextureManager().release(id);
        SLOTS.clear(slot);
        pixels -= size;
    }

    static int count() { return SLOTS.cardinality(); }
    static int pixels() { return pixels; }
}
