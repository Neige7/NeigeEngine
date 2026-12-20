package pers.neige.engine.client.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.minecraft.client.renderer.MultiBufferSource;

public record ItemRenderContext(@NonNull PoseStack stack, @NonNull MultiBufferSource buffers, int light, int overlay) {}
