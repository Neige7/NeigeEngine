package pers.neige.engine.client.effect.particle;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.PngInfo;
import org.jetbrains.annotations.Nullable;

/** Each preset holds one lease while in use. All ownership changes run on the client thread. */
final class ParticleTexture {
    private static final @NonNull Identifier GLOW = Identifier.withDefaultNamespace("textures/particle/glow.png");
    private static final int MAX_BYTES = 1024 * 1024;
    // RenderTypes caches by identifier. Recycle a finite set across restarts and resource reloads.
    private static final @NonNull BitSet SLOTS = new BitSet();
    private static final @NonNull Map<String, Allocation> LIVE = new HashMap<>();
    private static final class Allocation {
        final Identifier id;
        final int slot, size;
        int users = 1;

        Allocation(Identifier id, int slot, int size) {
            this.id = id;
            this.slot = slot;
            this.size = size;
        }

        void dispose() {
            Minecraft.getInstance().getTextureManager().release(id);
            SLOTS.clear(slot);
            textures--;
            pixels -= size;
        }
    }

    // Refresh replaces or closes every particle on the client thread. Free the old generation before
    // charging the next one, even when several groups still hold leases for the same path.
    static void invalidate() {
        LIVE.values().forEach(Allocation::dispose);
        LIVE.clear();
    }

    static int pixels, textures;
    private final @NonNull String path;
    private int references;
    private @Nullable Allocation allocation;
    @NonNull Identifier id = GLOW;
    @NonNull String fallback = "";

    ParticleTexture(@NonNull String path) {
        this.path = path;
    }

    boolean used() { return references > 0; }

    // Long flipbooks are common. Limit decoded area as well as the longest edge,
    // without increasing the shared texture budget or the compressed byte limit.
    static final class Budget {
        static boolean fits(int width, int height, int leased) {
            if (width < 1 || height < 1 || width > 2048 || height > 2048 || leased < 0) return false;
            int size = width * height;
            return size <= 1_048_576 && leased <= 2_097_152 - size;
        }
    }

    void retain() {
        if (++references > 1) return;
        val live = LIVE.get(path);
        if (live != null) {
            live.users++;
            allocation = live;
            id = live.id;
            fallback = "";
            return;
        }
        val key = Identifier.tryParse(path);
        fallback = "invalid-texture";
        if (key == null || path.contains("..") || !path.endsWith(".png")) return;
        val mc = Minecraft.getInstance();
        try (val stream = mc.getResourceManager().open(key)) {
            val bytes = stream.readNBytes(MAX_BYTES + 1);
            int slot = SLOTS.nextClearBit(0);
            if (bytes.length > MAX_BYTES || slot >= 48) {
                fallback = "texture-limit";
                return;
            }
            val info = PngInfo.fromBytes(bytes);
            if (!Budget.fits(info.width(), info.height(), pixels)) {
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
                allocation = new Allocation(runtime, slot, info.width() * info.height());
                LIVE.put(path, allocation);
                pixels += allocation.size;
                textures++;
                fallback = "";
            } finally {
                if (allocation == null && texture != null) texture.close();
                else if (allocation == null) image.close();
            }
        } catch (IOException | RuntimeException failure) {
            fallback = "texture-unavailable";
        }
    }

    void release() {
        if (--references != 0 || allocation == null) return;
        val released = allocation;
        allocation = null;
        id = GLOW;
        // Old leases must never free a slot reused by the new pack.
        if (--released.users == 0 && LIVE.remove(path, released)) released.dispose();
    }
}
