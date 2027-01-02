package pers.neige.engine.client.effect.navigation;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import pers.neige.engine.client.effect.Vertices;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import pers.neige.engine.client.effect.world.WorldEffects;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Block;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.NavigationCommand;
import pers.neige.engine.common.network.NavigationStyle;

/** Visual guidance for one destination. Never moves the player or loads chunks. */
public final class Navigation {
    private static final @NonNull ContextKey<Frame> FRAME =
        new ContextKey<>(Identifier.fromNamespaceAndPath("neigeengine", "navigation"));
    private static final @NonNull ContextKey<StyledFrame> STYLED =
        new ContextKey<>(Identifier.fromNamespaceAndPath("neigeengine", "navigation_style"));
    private static final int TURQUOISE = 0xE042FCE2;
    private static final int GOLD = 0xFFFFCE5A;
    private static final class Metrics {
        volatile @Nullable Frame drawn;
        volatile @Nullable StyledFrame arrow;
        volatile @Nullable StyledFrame line;
        int hudFrames;
    }

    @RequiredArgsConstructor
    private static final class Frame {
        final @NonNull List<Cell> path;
        final @Nullable Vec3 target;
        final @NonNull Metrics metrics;
        int number;
        int vertices;
    }

    @RequiredArgsConstructor
    private static final class StyledFrame {
        final @Nullable NavigationArrow.Frame arrow;
        final @Nullable NavigationLine line;
        final @NonNull Metrics metrics;
        int arrowFrames;
        int arrowVertices;
        int lineFrames;
        int lineVertices;
    }

    private final @NonNull BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private @Nullable LevelChunk readChunk;
    private final @NonNull List<LevelChunk> chunks = new ArrayList<>();
    private @Nullable NavigationCommand destination;
    private @Nullable ClientLevel level;
    private @NonNull Vec3 target = Vec3.ZERO;
    private @NonNull NavigationRoute route = new NavigationRoute();
    private @NonNull Metrics metrics = new Metrics();
    private @NonNull String styleId = "";
    private @Nullable NavigationStyle style;
    private @NonNull List<Cell> visiblePath = List.of();
    private @Nullable NavigationArrow arrow;
    private @Nullable Vec3 turn;
    private @Nullable NavigationLine line;
    private double distance;
    // Include late submissions even after clear() detached their per-command metrics.
    private volatile long framesTotal;
    private long hudFramesTotal;
    private volatile long arrowFramesTotal;
    private volatile long lineFramesTotal;

    public boolean command(@NonNull String text) {
        return begin(text, "", null);
    }

    public boolean command(@NonNull String text, @NonNull String id, @NonNull NavigationStyle next,
                    @NonNull WorldEffects world, @NonNull NbtCompound presets) {
        if (!begin(text, id, next)) return false;
        refresh(world, presets);
        return true;
    }

    private boolean begin(@NonNull String text, @NonNull String id, @Nullable NavigationStyle appearance) {
        val mc = Minecraft.getInstance();
        val player = mc.player;
        if (player == null || mc.level == null) return false;
        val next = NavigationCommand.parse(text, player.getX(), player.getY(), player.getZ());
        if (next == null || appearance != null && next.stop()) return false;
        if (next.stop()) {
            clear();
            route.status = "stopped";
        } else {
            deactivate();
            route = new NavigationRoute(appearance == null || appearance.groundLine() || appearance.turn());
            styleId = id;
            style = appearance;
            destination = next;
            level = mc.level;
            target = new Vec3(next.x(), next.y(), next.z());
            tick();
        }
        return true;
    }

    public void refresh(@NonNull WorldEffects world, @NonNull NbtCompound presets) {
        if (style != null && style.arrow()) arrow = NavigationArrow.load(style.model(), world, presets);
    }

    public void clear() {
        deactivate();
        route = new NavigationRoute();
        distance = 0;
        target = Vec3.ZERO;
    }

    private void deactivate() {
        destination = null;
        level = null;
        metrics = new Metrics();
        styleId = "";
        style = null;
        visiblePath = List.of();
        chunks.clear();
        arrow = null;
        turn = null;
        line = null;
    }

    public void tick() {
        val dest = destination;
        if (dest == null) return;
        val mc = Minecraft.getInstance();
        val player = mc.player;
        val world = mc.level;
        if (player == null || world == null || world != level || !player.isAlive()) {
            clear();
            return;
        }
        if (dest.entity() != null) {
            val entity = pers.neige.engine.client.platform.ClientAccess.entity(world, dest.entity());
            if (entity == null || !entity.isAlive()) {
                clear();
                route.status = "target-missing";
                return;
            }
            target = entity.position();
        }
        distance = player.position().distanceTo(target);
        val start = cell(player.position());
        val goal = cell(target);
        val previous = route.points;
        // A view distance change can replace the cache without emitting an unload for every chunk.
        for (int i = 0; i < chunks.size(); i++) {
            val owner = chunks.get(i);
            val pos = owner.getPos();
            if (world.getChunkSource().getChunkNow(pos.x(), pos.z()) != owner) {
                route.invalidate();
                break;
            }
        }
        try {
            route.update(start, goal, distance, dest.radius(), (x, y, z) -> inspect(world, x, y, z));
        } finally {
            // A chunk at the same coordinates can be replaced between ticks.
            readChunk = null;
        }
        if (route.status.equals("arrived")) {
            deactivate();
            return;
        }
        if (previous != route.points) rememberChunks(world);
        val end = route.endpoint(goal);
        if (previous != route.points || visiblePath.isEmpty()
            || !visiblePath.get(0).equals(start) || !visiblePath.get(visiblePath.size() - 1).equals(end)) updatePath(start, end);
    }

    // Rebuild only on a new or trimmed immutable path, so walked chunks no longer invalidate the route.
    private void rememberChunks(@NonNull ClientLevel world) {
        chunks.clear();
        LevelChunk last = null;
        for (val point : route.points) {
            int x = point.x() >> 4, z = point.z() >> 4;
            if (last != null && last.getPos().x() == x && last.getPos().z() == z) continue;
            last = world.getChunkSource().getChunkNow(x, z);
            if (last == null) {
                chunks.clear();
                route.invalidate();
                return;
            }
            if (!chunks.contains(last)) chunks.add(last);
        }
    }

    private void updatePath(@NonNull Cell start, @Nullable Cell end) {
        // The player or destination can change cells between two scheduled searches.
        val current = end == null ? List.<Cell>of() : NavigationArrow.remaining(route.points, start, end);
        if (current == visiblePath) return;
        visiblePath = current;
        if (style == null) return;
        var corner = style.turn() ? NavigationArrow.turn(current) : null;
        if (corner == null && style.turn() && current.size() > 1 && route.status.equals("partial")) corner = end;
        turn = corner == null ? null : new Vec3(corner.x() + .5, corner.y(), corner.z() + .5);
        line = style.groundLine() && current.size() > 1 ? NavigationLine.of(current, line) : null;
    }

    private static @NonNull Cell cell(@NonNull Vec3 pos) {
        return new Cell((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
    }

    private @NonNull Block inspect(@NonNull ClientLevel level, int x, int y, int z) {
        cursor.set(x, y, z);
        if (!level.isInWorldBounds(cursor)) return Block.BLOCKED;
        var chunk = readChunk;
        if (chunk == null || chunk.getPos().x() != (x >> 4) || chunk.getPos().z() != (z >> 4)) {
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) return Block.UNKNOWN;
            readChunk = chunk;
        }
        val state = chunk.getBlockState(cursor);
        // Powder snow looks empty without entity context, but leather boots can support a player on top.
        if (!state.getFluidState().isEmpty() || state.is(Blocks.POWDER_SNOW)) return Block.BLOCKED;
        if (state.is(Blocks.MAGMA_BLOCK)) return Block.HAZARD_FLOOR;
        if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
            || state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) > 0) return Block.HAZARD_OPEN;
        if (state.isCollisionShapeFullBlock(level, cursor)) return Block.FLOOR;
        // Restrict partial support to vanilla top slabs. Collision height alone would also admit stairs.
        if (state.getBlock() instanceof SlabBlock slab && state.getValue(SlabBlock.TYPE) == SlabType.TOP
            && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(slab).getNamespace())) return Block.TOP_SLAB;
        return state.getCollisionShape(level, cursor).isEmpty() ? Block.OPEN : Block.BLOCKED;
    }

    // A replacement hotbar cancels its layer's Post event. The HUD still completes, even with F1.
    public void hud(@NonNull RenderGuiEvent.Post event) {
        if (destination == null) return;
        val mc = Minecraft.getInstance();
        val player = mc.player;
        if (player == null || mc.gui.hud.isHidden()) return;
        val graphics = event.getGuiGraphics();
        int center = graphics.guiWidth() / 2;
        double bearing = Math.toDegrees(Math.atan2(player.getX() - target.x, target.z - player.getZ()));
        double relative = Math.IEEEremainder(bearing - player.getYRot(), 360);
        int marker = center + (int) Math.clamp(relative * 0.5, -48, 48);
        graphics.fill(center - 50, 6, center + 51, 9, 0x900F202C);
        graphics.fill(center, 5, center + 1, 11, 0xDDFFFFFF);
        int color = visiblePath.isEmpty() || route.status.equals("partial") ? GOLD : TURQUOISE;
        for (int i = 0; i < 4; i++) graphics.fill(marker - i, 8 - i, marker + i + 1, 9 - i, color);
        graphics.centeredText(mc.font, Math.ceil(distance * 10) / 10 + " m", center, 12, color);
        metrics.hudFrames++;
        hudFramesTotal++;
    }

    public void extract(@NonNull ExtractLevelRenderStateEvent event) {
        if (destination == null || level != event.getLevel()) return;
        val camera = event.getCamera();
        if (style == null) {
            val marker = target.distanceToSqr(camera.position()) <= 128 * 128 ? target : null;
            if (marker != null || visiblePath.size() > 1) {
                event.getRenderState().setRenderData(FRAME, new Frame(visiblePath, marker, metrics));
            } else metrics.drawn = null;
            return;
        }
        if (camera != Minecraft.getInstance().gameRenderer.mainCamera()) return;
        val pointer = arrow == null ? null : arrow.extract(event, target, turn);
        if (pointer == null) metrics.arrow = null;
        if (pointer != null || line != null) {
            event.getRenderState().setRenderData(STYLED, new StyledFrame(pointer, line, metrics));
        }
    }

    public void submit(@NonNull SubmitCustomGeometryEvent event) {
        val state = event.getLevelRenderState();
        val styled = state.getRenderData(STYLED);
        if (styled != null) {
            submit(event, styled);
            return;
        }
        val frame = state.getRenderData(FRAME);
        if (frame == null) return;
        val camera = state.cameraRenderState.pos;
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), RenderTypes.debugQuads(), (pose, out) -> {
            val matrix = pose.pose();
            int count = 0;
            for (int i = 1; i < frame.path.size(); i++) {
                val from = frame.path.get(i - 1);
                val to = frame.path.get(i);
                float x = (float) (from.x() + 0.5 - camera.x);
                float y = (float) (from.y() + 0.04 - camera.y);
                float z = (float) (from.z() + 0.5 - camera.z);
                int dx = to.x() - from.x(), dz = to.z() - from.z();
                for (int side = -1; side <= 1; side += 2) {
                    float left = x - side * dz * 0.22f, front = z + side * dx * 0.22f;
                    Vertices.color(out, matrix, x + dx * 0.22f, y, z + dz * 0.22f, TURQUOISE);
                    Vertices.color(out, matrix, left, y, front, TURQUOISE);
                    Vertices.color(out, matrix, left - dx * 0.14f, y, front - dz * 0.14f, TURQUOISE);
                    Vertices.color(out, matrix, x + dx * 0.08f, y, z + dz * 0.08f, TURQUOISE);
                    count += 4;
                }
            }
            if (frame.target != null) {
                val point = frame.target.subtract(camera);
                beacon(matrix, out, point, 0.12f, 0);
                beacon(matrix, out, point, 0, 0.12f);
                count += 8;
            }
            // Publish the exact extracted path and vertex count together after the last write.
            val previous = frame.metrics.drawn;
            frame.number = previous == null ? 1 : previous.number + 1;
            frame.vertices = count;
            frame.metrics.drawn = frame;
            framesTotal++;
        });
    }

    private void submit(@NonNull SubmitCustomGeometryEvent event, @NonNull StyledFrame frame) {
        val camera = event.getLevelRenderState().cameraRenderState;
        val nodes = event.getSubmitNodeCollector();
        val stack = event.getPoseStack();
        if (frame.line != null) {
            nodes.submitCustomGeometry(stack, RenderTypes.debugQuads(), (pose, out) -> {
                frame.lineVertices = frame.line.draw(camera.pos, pose.pose(), out);
                val previous = frame.metrics.line;
                frame.lineFrames = previous == null ? 1 : previous.lineFrames + 1;
                frame.metrics.line = frame;
                lineFramesTotal++;
            });
        }
        if (frame.arrow != null) {
            nodes.submitCustomGeometry(stack, frame.arrow.type(), (pose, out) -> {
                frame.arrowVertices = frame.arrow.draw(pose.pose(), out, camera.orientation);
                val previous = frame.metrics.arrow;
                frame.arrowFrames = previous == null ? 1 : previous.arrowFrames + 1;
                frame.metrics.arrow = frame;
                arrowFramesTotal++;
            });
        }
    }

    private static void beacon(@NonNull Matrix4fc matrix, @NonNull VertexConsumer out, @NonNull Vec3 point, float x, float z) {
        float px = (float) point.x, py = (float) point.y, pz = (float) point.z;
        Vertices.color(out, matrix, px - x, py, pz - z, GOLD);
        Vertices.color(out, matrix, px + x, py, pz + z, GOLD);
        Vertices.color(out, matrix, px + x, py + 3, pz + z, GOLD & 0x18FFFFFF);
        Vertices.color(out, matrix, px - x, py + 3, pz - z, GOLD & 0x18FFFFFF);
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        val latest = metrics.drawn;
        val drawn = latest != null && latest.path == visiblePath ? latest : null;
        val drawnLine = metrics.line;
        val drawnArrow = metrics.arrow;
        // A late submission of a superseded path or model is only counted in the lifetime totals.
        boolean hasLine = drawnLine != null && drawnLine.line == line;
        val pointer = drawnArrow != null && drawnArrow.arrow.arrow() == arrow ? drawnArrow.arrow : null;
        result.addProperty("status", route.status);
        result.addProperty("reason", route.reason.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        result.addProperty("visits", route.visits);
        result.addProperty("regions", route.regions);
        result.addProperty("distance", distance);
        result.addProperty("target-x", target.x);
        result.addProperty("target-y", target.y);
        result.addProperty("target-z", target.z);
        result.addProperty("path-points", route.points.size());
        result.add("path", path(route.points));
        result.add("drawn-path", drawn != null ? path(drawn.path) : hasLine ? path(visiblePath) : new JsonArray());
        result.addProperty("replans", route.replans);
        result.addProperty("frames", drawn == null ? 0 : drawn.number);
        result.addProperty("vertices", drawn == null ? 0 : drawn.vertices);
        result.addProperty("hud-frames", metrics.hudFrames);
        result.addProperty("frames-total", framesTotal);
        result.addProperty("hud-frames-total", hudFramesTotal);
        result.addProperty("style", styleId);
        result.addProperty("arrow-frames", pointer == null ? 0 : drawnArrow.arrowFrames);
        result.addProperty("arrow-frames-total", arrowFramesTotal);
        result.addProperty("arrow-vertices", pointer == null ? 0 : drawnArrow.arrowVertices);
        result.addProperty("arrow-model", pointer == null ? "" : pointer.modelId());
        result.addProperty("arrow-view", pointer == null ? "" : pointer.first() ? "first" : "third");
        result.add("arrow-tail", pointer == null ? new JsonArray() : pointer.endpoint(false));
        result.add("arrow-tip", pointer == null ? new JsonArray() : pointer.endpoint(true));
        val aim = new JsonArray(3);
        if (pointer != null) {
            aim.add(pointer.target().x);
            aim.add(pointer.target().y);
            aim.add(pointer.target().z);
        }
        result.add("arrow-target", aim);
        result.addProperty("line-frames", hasLine ? drawnLine.lineFrames : 0);
        result.addProperty("line-frames-total", lineFramesTotal);
        result.addProperty("line-vertices", hasLine ? drawnLine.lineVertices : 0);
        result.addProperty("line-color", hasLine ? NavigationLine.COLOR : 0);
        result.add("line-points", hasLine ? line.points() : new JsonArray());
        return result;
    }

    private static @NonNull JsonArray path(@NonNull List<Cell> points) {
        int count = Math.min(points.size(), NavigationRoute.MAX_STEPS + 1);
        val result = new JsonArray(count);
        for (int i = 0; i < count; i++) {
            val cell = points.get(i);
            val coordinates = new JsonArray(3);
            coordinates.add(cell.x());
            coordinates.add(cell.y());
            coordinates.add(cell.z());
            result.add(coordinates);
        }
        return result;
    }
}
