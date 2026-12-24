package pers.neige.engine.client.effect.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.world.DecorationModel;

/** Resolved player-head profiles may provide a "neige_model" property pointing
 * at an explicitly registered asset. Ordinary heads always use the vanilla renderer. */
public final class SkullModels {
    public static final String PROPERTY = "neige_model";
    public static final int MAX_RANGE = 128;
    private static volatile Map<String, Definition> models = Map.of();

    private SkullModels() {}

    public record Definition(DecorationModel model, double range, boolean forceRender,
                             Vec3 offset, Vec3 scale, AABB outline) {
        public Definition {
            if (model == null || !(range > 0 && range <= MAX_RANGE) ||
                    !(scale.x > 0 && scale.y > 0 && scale.z > 0) || !Double.isFinite(scale.lengthSqr()) ||
                    !Double.isFinite(offset.lengthSqr()) || !Float.isFinite((float) scale.lengthSqr()) ||
                    !Float.isFinite((float) offset.lengthSqr()) || !(outline.getXsize() > 0) ||
                    !(outline.getYsize() > 0) || !(outline.getZsize() > 0) ||
                    !Double.isFinite(outline.getSize())) throw new IllegalArgumentException("Invalid block model");
        }
        public VoxelShape shape(int steps) {
            var b = SkullBounds.rotated(new SkullBounds(outline.minX, outline.minY, outline.minZ,
                    outline.maxX, outline.maxY, outline.maxZ), steps);
            return Shapes.box(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
        }
    }

    public record Frame(Definition definition, BlockPos pos, int rotation, float time, int light, boolean visible) {
        public void submit(PoseStack pose, SubmitNodeCollector nodes) {
            if (!visible) return;
            pose.pushPose();
            try {
                pose.translate(.5, 0, .5);
                pose.rotateDegrees(Axis.YP, -22.5f * rotation);
                Vec3 delta = definition.offset;
                pose.translate(delta.x, delta.y, delta.z);
                Vec3 scale = definition.scale;
                pose.scale((float)scale.x, (float)scale.y, (float)scale.z);
                definition.model.submit(pose, nodes, time, light);
            } finally {
                pose.popPose();
            }
        }
    }

    public interface Holder {
        void neigeengine$frame(@Nullable Frame frame);
        @Nullable Frame neigeengine$frame();
    }

    /** Replace only one namespace. Reloading or disconnecting cannot discard other mods' data. */
    public static synchronized void replace(String namespace, Map<Identifier, Definition> entries) {
        var next = new HashMap<>(models);
        next.keySet().removeIf(key -> key.startsWith(namespace + ":"));
        entries.forEach((id, def) -> {
            if (!namespace.equals(id.getNamespace())) throw new IllegalArgumentException("Wrong namespace");
            next.put(id.toString(), def);
        });
        models = Map.copyOf(next);
    }

    public static @Nullable Definition lookup(SkullBlockEntity skull) {
        var registry = models;
        if (registry.isEmpty() || !skull.getBlockState().is(Blocks.PLAYER_HEAD)) return null;
        var profile = skull.getOwnerProfile();
        if (profile == null) return null;
        var properties = profile.partialProfile().properties().get(PROPERTY);
        if (properties.size() != 1) return null;
        return registry.get(properties.iterator().next().value());
    }

    public static @Nullable Frame extract(SkullBlockEntity skull, Vec3 camera, float partial, int light) {
        Definition def = lookup(skull);
        if (def == null || skull.getLevel() == null) return null;
        BlockPos pos = skull.getBlockPos();
        boolean visible = pos.distToCenterSqr(camera) <= def.range * def.range;
        return new Frame(def, pos, skull.getBlockState().getValue(SkullBlock.ROTATION),
                def.model.time(skull.getLevel().getGameTime(), partial), light, visible);
    }
}
