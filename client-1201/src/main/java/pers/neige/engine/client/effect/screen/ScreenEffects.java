package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import pers.neige.engine.client.platform.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import pers.neige.engine.client.platform.PngInfo;
import pers.neige.engine.client.platform.ResourceLocations;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ScreenShader;

/** A single pre-HUD layer. No global shader, camera or settings are replaced. */
public final class ScreenEffects {
    private @Nullable ScreenPost blurPass;
    private static final @NonNull ResourceLocation MASK = ResourceLocations.fromNamespaceAndPath("neigeengine", "runtime/vignette");
    private static final @NonNull ResourceLocation OVERLAY = ResourceLocations.fromNamespaceAndPath("neigeengine", "runtime/screen-overlay");
    private static final int MAX_PNG_BYTES = 4 * 1024 * 1024;
    private static final int SIZE = 64;
    private @Nullable ScreenPreset active;
    private @Nullable ClientLevel level;
    private @Nullable ScreenPost post;
    private @NonNull String id = "";
    private boolean textureReady;
    private @NonNull String fallback = "";
    private @NonNull String blurFallback = "";
    private boolean maskReady, maskFailed;
    private int age, frames, blurFrames, vignetteFrames, textureFrames, refreshes;
    private float progress;

    public void register() {
        val bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.addListener(this::render);
        bus.addListener(this::post);
    }

    public void play(@NonNull String id, @NonNull NbtCompound data) {
        val next = ScreenPreset.read(data);
        val shader = data.contains("shader") ? ScreenShader.parse(data) : null;
        stop("*");
        if (shader != null) post = new ScreenPost(shader);
        level = Minecraft.getInstance().level;
        this.id = id;
        active = next;
        age = frames = blurFrames = vignetteFrames = textureFrames = refreshes = 0;
        progress = 0;
        resolve();
    }

    public void tick() {
        if (active != null && (++age >= active.duration() || level == null || level != Minecraft.getInstance().level)) stop("*");
    }

    public void stop(@NonNull String target) {
        if (!target.equals("*") && !target.equals(id)) return;
        release();
        id = "";
        active = null;
        level = null;
        progress = 0;
    }

    public void refresh() {
        if (active == null) return;
        val shader = post == null ? null : post.shader;
        release();
        if (shader != null) post = new ScreenPost(shader);
        refreshes++;
        resolve();
    }

    private void release() {
        if (post != null) post.close();
        post = null;
        if (blurPass != null) blurPass.close();
        blurPass = null;
        if (maskReady) Minecraft.getInstance().getTextureManager().release(MASK);
        if (textureReady) Minecraft.getInstance().getTextureManager().release(OVERLAY);
        maskReady = maskFailed = false;
        textureReady = false;
        fallback = blurFallback = "";
    }

    private void resolve() {
        val path = active.texture();
        if (path.isEmpty()) return;
        val asset = ResourceLocation.tryParse(path);
        fallback = "missing-texture";
        if (asset == null || !path.endsWith(".png") || path.contains("..")) return;
        val resource = Minecraft.getInstance().getResourceManager().getResource(asset);
        if (resource.isEmpty()) return;
        try (val input = resource.get().open()) {
            val bytes = input.readNBytes(MAX_PNG_BYTES + 1);
            val header = PngInfo.fromBytes(bytes);
            if (bytes.length > MAX_PNG_BYTES || header.width() > 2048 || header.height() > 2048) {
                fallback = "oversized-texture";
                return;
            }
            register(OVERLAY, NativeImage.read(bytes));
            textureReady = true;
            fallback = "";
        } catch (IOException | RuntimeException unavailable) {
            fallback = "texture-unavailable";
        }
    }

    private static void register(@NonNull ResourceLocation name, @NonNull NativeImage image) {
        DynamicTexture dynamic = null;
        try {
            dynamic = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(name, dynamic);
        } catch (RuntimeException unavailable) {
            if (dynamic == null) image.close();
            else dynamic.close();
            throw unavailable;
        }
    }

    private boolean mask() {
        if (maskReady || maskFailed) return maskReady;
        try {
            val image = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, false);
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    image.setPixelRGBA(x, y, ScreenPreset.mask((x + 0.5) * 2 / SIZE - 1, (y + 0.5) * 2 / SIZE - 1));
                }
            }
            register(MASK, image);
            maskReady = true;
        } catch (RuntimeException unavailable) {
            maskFailed = true;
            fallback = "vignette-unavailable";
        }
        return maskReady;
    }

    private @NonNull String blur(@NonNull GuiGraphicsExtractor graphics) {
        val mc = Minecraft.getInstance();
        if (mc.screen != null || mc.getOverlay() != null) return "menu";
        graphics.getGraphics().flush();
        if (blurPass == null) blurPass = new ScreenPost(null);
        blurPass.draw(new Vector4f());
        if (blurPass.fallback.isEmpty()) blurFrames++;
        return blurPass.fallback;
    }

    public void post(@NonNull RenderLevelStageEvent event) {
        val mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL
            || post == null || active == null || level != mc.level || mc.getOverlay() != null) return;
        float time = age + event.getPartialTick();
        float amount = active.progress(time);
        if (amount <= 0) return;
        val shader = post.shader;
        float strength = shader.intensity() * (active.transition() == ScreenPreset.Transition.FADE ? amount : 1);
        float edge = switch (active.transition()) {
            case FADE -> -1;
            case WIPE -> amount;
            case CURTAIN -> -1 - amount;
        };
        post.draw(new Vector4f(shader.mode().ordinal(), strength, time / 20, edge));
    }

    public void render(@NonNull RenderGuiEvent.Pre event) {
        if (active == null || Minecraft.getInstance().level == null) return;
        progress = active.progress(age + event.getPartialTick());
        if (progress <= 0) return;
        val graphics = new pers.neige.engine.client.platform.GuiGraphicsExtractor(event.getGuiGraphics());
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (active.blur()) blurFallback = blur(graphics);
        int right = active.transition() == ScreenPreset.Transition.WIPE ? Math.round(width * progress) : width;
        int top = active.transition() == ScreenPreset.Transition.CURTAIN ? Math.round(height * (1 - progress) / 2) : 0;
        if (right < 1 || top * 2 >= height) return;
        boolean clip = top > 0 || right < width;
        if (clip) graphics.enableScissor(0, top, right, height - top);
        try {
            float alpha = active.transition() == ScreenPreset.Transition.FADE ? progress : 1;
            int tint = ScreenPreset.opacity(active.tint(), alpha);
            if ((tint >>> 24) > 0) graphics.fill(0, 0, width, height, tint);
            if (textureReady) {
                graphics.blit(OVERLAY, 0, 0, 0, 0, width, height, 1, 1, 1, 1,
                    ScreenPreset.opacity(-1, alpha));
                textureFrames++;
            }
            int edge = ScreenPreset.opacity(active.vignette(), alpha);
            if ((edge >>> 24) > 0 && mask()) {
                graphics.blit(MASK, 0, 0, 0, 0, width, height, SIZE, SIZE, SIZE, SIZE, edge);
                vignetteFrames++;
            }
            if (!textureReady && (tint >>> 24) == 0 && (!fallback.isEmpty() || !blurFallback.isEmpty())) {
                graphics.fill(0, 0, width, height, ScreenPreset.opacity(0x32131b2c, alpha));
            }
            frames++;
        } finally {
            if (clip) graphics.disableScissor();
        }
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        result.addProperty("id", id);
        result.addProperty("active", active != null);
        result.addProperty("age", age);
        result.addProperty("progress", progress);
        result.addProperty("frames", frames);
        result.addProperty("blur-frames", blurFrames);
        result.addProperty("vignette-frames", vignetteFrames);
        result.addProperty("texture-frames", textureFrames);
        result.addProperty("mask-ready", maskReady);
        result.addProperty("texture-ready", textureReady);
        result.addProperty("refreshes", refreshes);
        result.addProperty("fallback", fallback);
        result.addProperty("blur-fallback", blurFallback);
        result.addProperty("shader", post == null ? "" : post.shader.mode().name());
        result.addProperty("shader-fallback", post == null ? "" : post.fallback);
        result.addProperty("shader-pixels", post == null ? 0 : post.pixels);
        result.addProperty("shader-frames", post == null ? 0 : post.frames);
        return result;
    }
}
