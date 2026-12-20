package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.PngInfo;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** One set of six textures per viewer. A partial or malformed set never reaches the render pass. */
final class ClientSkybox {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private final @NonNull List<GpuTextureView> textures = new ArrayList<>(6);
    volatile @NonNull String fallback = "";
    volatile int size, frames, refreshes;

    void load(@NonNull List<String> paths) {
        close();
        fallback = "";
        val resources = Minecraft.getInstance().getResourceManager();
        for (val path : paths) {
            try (val stream = resources.open(Identifier.parse(path))) {
                val bytes = stream.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) {
                    fallback = "oversized-face";
                    break;
                }
                val info = PngInfo.fromBytes(bytes);
                if (info.width() < 1 || info.width() > 1024 || info.width() != info.height()
                    || size != 0 && info.width() != size) {
                    fallback = "invalid-size";
                    break;
                }
                size = info.width();
                try (val image = NativeImage.read(bytes)) {
                    val texture = WorldShader.allocate("NeigeEngine sky " + textures.size(), size, size);
                    textures.add(texture);
                    RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.texture(), image);
                }
            } catch (IOException | RuntimeException failure) {
                fallback = "unavailable-face";
                break;
            }
        }
        if (!fallback.isEmpty()) close();
    }

    void draw(@NonNull CameraRenderState camera) {
        if (size == 0 || camera.entityRenderState.doesMobEffectBlockSky
            || camera.fogType != FogType.ATMOSPHERIC && camera.fogType != FogType.NONE) return;
        val inverse = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix).invert();
        if (!inverse.isFinite()) return;
        try {
            WorldShader.SKY.draw(textures, inverse, new Vector4f());
            frames++;
        } catch (RuntimeException failure) {
            fallback = "sky-shader-unavailable";
            close();
        }
    }

    void close() {
        WorldShader.SKY.close();
        textures.forEach(WorldShader::release);
        textures.clear();
        size = 0;
    }
}
