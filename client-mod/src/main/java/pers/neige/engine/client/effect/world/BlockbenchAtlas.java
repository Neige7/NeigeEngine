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

/** Client-thread allocation. Recycle names after the last lease so RenderType caches stay bounded. */
final class BlockbenchAtlas {
    private static final @NonNull BitSet SLOTS = new BitSet();
    private static int pixels;
    private final int slot, size;
    final @NonNull Identifier id;

    BlockbenchAtlas(@NonNull TextureSheet sheet) throws IOException {
        size = sheet.width * sheet.height;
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
                    if (source.getWidth() != tile.width || source.getHeight() != tile.height) {
                        throw new IllegalArgumentException("unexpected PNG size");
                    }
                    source.copyRect(image, 0, 0, tile.x, tile.y, tile.width, tile.height, false, false);
                }
            }
            texture = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        } catch (IOException | RuntimeException | Error failure) {
            if (texture == null) image.close();
            else texture.close();
            throw failure;
        }
        SLOTS.set(slot);
        pixels += size;
    }

    void release() {
        Minecraft.getInstance().getTextureManager().release(id);
        SLOTS.clear(slot);
        pixels -= size;
    }

    static int count() { return SLOTS.cardinality(); }
    static int pixels() { return pixels; }
}
