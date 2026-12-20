package pers.neige.engine.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.PngInfo;

/** One bounded PNG per layer. Retry missing or broken resources only after refresh. */
final class MapTexture {
    final @NonNull Identifier id;
    private final int maxBytes, maxWidth, maxHeight;
    int width, height, uploads;
    private @NonNull String path = "";
    private boolean ready, failed;

    MapTexture(@NonNull String layer, int maxBytes, int maxWidth, int maxHeight) {
        id = Identifier.fromNamespaceAndPath("neigeengine", "runtime/map-" + layer);
        this.maxBytes = maxBytes;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    void configure(@NonNull String path) {
        release();
        this.path = path;
        uploads = 0;
    }

    void release() {
        if (ready) Minecraft.getInstance().getTextureManager().release(id);
        ready = failed = false;
        width = height = 0;
    }

    boolean failed() {
        return failed;
    }

    void resolve() {
        if (ready || failed || path.isBlank()) return;
        failed = true;
        val asset = Identifier.tryParse(path);
        if (asset == null || !path.endsWith(".png") || path.contains("..")) return;
        val mc = Minecraft.getInstance();
        try (val input = mc.getResourceManager().open(asset)) {
            val bytes = input.readNBytes(maxBytes + 1);
            val header = PngInfo.fromBytes(bytes);
            if (bytes.length > maxBytes || header.width() > maxWidth || header.height() > maxHeight) return;
            val image = NativeImage.read(bytes);
            DynamicTexture dynamic = null;
            try {
                dynamic = new DynamicTexture(id::toString, image);
                mc.getTextureManager().register(id, dynamic);
                width = header.width();
                height = header.height();
                uploads++;
                ready = true;
                failed = false;
            } finally {
                if (!ready && dynamic != null) dynamic.close();
                else if (!ready) image.close();
            }
        } catch (IOException | RuntimeException unavailable) {
            // Retain the terrain or the solid health bar on failure.
        }
    }

    boolean draw(@NonNull GuiGraphicsExtractor graphics, int x, int y, int w, int h, int filled, int color) {
        if (filled <= 0) return false;
        resolve();
        if (!ready) {
            graphics.fill(x, y, x + filled, y + h, color);
            return false;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, filled, h, filled, h, w, h);
        return true;
    }
}
