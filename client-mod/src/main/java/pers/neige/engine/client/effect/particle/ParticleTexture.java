package pers.neige.engine.client.effect.particle;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.BitSet;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.PngInfo;

/** Shared by live instances of one preset. All ownership changes run on the client thread. */
final class ParticleTexture {
    private static final @NonNull Identifier GLOW = Identifier.withDefaultNamespace("textures/particle/glow.png");
    private static final int MAX_BYTES = 1024 * 1024;
    // RenderTypes caches by identifier. Recycle a finite set across restarts and resource reloads.
    private static final @NonNull BitSet SLOTS = new BitSet();
    static int pixels, textures;
    private final @NonNull String path;
    private int references, size, slot;
    @NonNull Identifier id = GLOW;
    @NonNull String fallback = "";

    ParticleTexture(@NonNull String path) {
        this.path = path;
    }

    boolean used() { return references > 0; }

    void retain() {
        if (++references > 1) return;
        val key = Identifier.tryParse(path);
        fallback = "invalid-texture";
        if (key == null || path.contains("..") || !path.endsWith(".png")) return;
        val mc = Minecraft.getInstance();
        try (val stream = mc.getResourceManager().open(key)) {
            val bytes = stream.readNBytes(MAX_BYTES + 1);
            slot = SLOTS.nextClearBit(0);
            if (bytes.length > MAX_BYTES || slot >= 48) {
                fallback = "texture-limit";
                return;
            }
            val info = PngInfo.fromBytes(bytes);
            if (info.width() < 1 || info.height() < 1 || info.width() > 512
                || info.height() > 512 || pixels + info.width() * info.height() > 2_097_152) {
                fallback = "texture-limit";
                return;
            }
            val image = NativeImage.read(bytes);
            DynamicTexture texture = null;
            try {
                val runtime = Identifier.fromNamespaceAndPath("neigeengine", "runtime/particle-" + slot);
                texture = new DynamicTexture(runtime::toString, image);
                mc.getTextureManager().register(runtime, texture);
                id = runtime;
                SLOTS.set(slot);
                size = info.width() * info.height();
                pixels += size;
                textures++;
                fallback = "";
            } finally {
                if (size == 0 && texture != null) texture.close();
                else if (size == 0) image.close();
            }
        } catch (IOException | RuntimeException failure) {
            fallback = "texture-unavailable";
        }
    }

    void release() {
        if (--references != 0 || size == 0) return;
        Minecraft.getInstance().getTextureManager().release(id);
        SLOTS.clear(slot);
        id = GLOW;
        textures--;
        pixels -= size;
        size = 0;
    }
}
