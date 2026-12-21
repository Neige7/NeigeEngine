package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.resources.ResourceLocation;
import pers.neige.engine.client.platform.PngInfo;
import pers.neige.engine.client.platform.ResourceLocations;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** One set of six textures per viewer. A partial or malformed set never reaches the render pass. */
final class ClientSkybox {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private final @NonNull List<DynamicTexture> textures = new ArrayList<>(6);
    private final int[] ids = new int[6];
    volatile @NonNull String fallback = "";
    volatile int size, frames, refreshes;

    void load(@NonNull List<String> paths) {
        close();
        fallback = "";
        val resources = Minecraft.getInstance().getResourceManager();
        for (val path : paths) {
            try (val stream = resources.open(ResourceLocations.parse(path))) {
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
                val image = NativeImage.read(bytes);
                try {
                    val texture = new DynamicTexture(image);
                    ids[textures.size()] = texture.getId();
                    textures.add(texture);
                } catch (RuntimeException error) {
                    image.close();
                    throw error;
                }
            } catch (IOException | RuntimeException failure) {
                fallback = "unavailable-face";
                break;
            }
        }
        if (!fallback.isEmpty()) close();
    }

    void draw(@NonNull RenderLevelStageEvent event) {
        val player = Minecraft.getInstance().player;
        if (textures.size() != 6 || player == null || player.hasEffect(MobEffects.BLINDNESS)
            || player.hasEffect(MobEffects.DARKNESS) || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        val inverse = new Matrix4f(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose()).invert();
        if (!inverse.isFinite()) return;
        try {
            WorldShader.SKY.draw(ids, inverse, new Vector4f());
            frames++;
        } catch (RuntimeException failure) {
            fallback = "sky-shader-unavailable";
            close();
        }
    }

    void close() {
        WorldShader.SKY.close();
        textures.forEach(DynamicTexture::close);
        textures.clear();
        size = 0;
    }
}
