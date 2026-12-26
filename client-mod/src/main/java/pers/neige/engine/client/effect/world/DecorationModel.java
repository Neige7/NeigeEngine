package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.nbt.NbtCompound;

/** Immutable, reusable Bedrock mesh for a block entity or world decoration.
 * The caller supplies the entire local-to-scene transform, including the anchor. */
public final class DecorationModel {
    private final BedrockModel model;
    private final @Nullable Identifier glow;
    private final @Nullable AnimationClip idle;
    private final int emission;
    private final boolean unlit;
    private final LongAdder vertices = new LongAdder();

    public DecorationModel(NbtCompound definition) throws IOException {
        // A standalone decoration does not own the engine's dynamic atlas lease.
        if (definition.getString("geometry", "").endsWith(".bbmodel")) {
            throw new IOException("A standalone decoration requires a Bedrock geometry");
        }
        model = new BedrockModel(definition);
        if (!model.available()) throw new IOException("Missing decoration texture");
        glow = definition.contains("glow") ? Identifier.parse(definition.getString("glow", "")) : null;
        idle = definition.contains("animations") ? model.clip(definition.getString("idle", "idle")) : null;
        if (definition.contains("animations") && idle == null) throw new IOException("Missing decoration animation");
        emission = (int)Math.round(Math.clamp(definition.getDouble("brightness", 0), 0, 100) * 0.15);
        unlit = !definition.getBoolean("lighting", true);
    }

    public long vertices() { return vertices.sum(); }
    public float time(long ticks, float partial) {
        if (idle == null) return 0;
        double seconds = (ticks + (double)partial) * 0.05;
        return (float)(idle.loop() ? seconds % idle.duration() : Math.min(seconds, idle.duration()));
    }

    public void submit(PoseStack stack, SubmitNodeCollector nodes, float time, int light) {
        int packed = unlit ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.lightCoordsWithEmission(light, emission);
        var base = unlit ? NeoForgeRenderTypes.getEntityUnlitTranslucent(model.texture())
                         : RenderTypes.entityTranslucent(model.texture());
        nodes.submitCustomGeometry(stack, base, (pose, out) -> {
            var sample = new ModelPose(idle, time, null, Set.of(), "", Map.of(), packed, OverlayTexture.NO_OVERLAY);
            vertices.add(model.drawModel(new Matrix4f(pose.pose()), out, sample));
        });
        if (glow == null && model.emissive()) {
            nodes.submitCustomGeometry(stack, model.emissionType(), (pose, out) -> {
                var sample = new ModelPose(idle, time, null, Set.of(), "", Map.of(), LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY);
                vertices.add(model.drawModel(new Matrix4f(pose.pose()), out, sample, true));
            });
        } else if (glow != null) {
            nodes.submitCustomGeometry(stack, NeoForgeRenderTypes.getEntityUnlitTranslucent(glow), (pose, out) -> {
                var sample = new ModelPose(idle, time, null, Set.of(), "", Map.of(), LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY);
                vertices.add(model.drawModel(new Matrix4f(pose.pose()), out, sample));
            });
        }
    }
}
