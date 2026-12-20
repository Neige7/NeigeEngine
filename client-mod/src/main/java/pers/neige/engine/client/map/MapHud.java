package pers.neige.engine.client.map;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.MapImage;

/** One server-authorized north-up surface map and its matching world layer. */
public final class MapHud {
    private static final @NonNull Identifier TEXTURE = Identifier.fromNamespaceAndPath("neigeengine", "runtime/map");
    private record Marker(@NonNull String label, @NonNull Vec3 point) {}
    private final @NonNull List<Marker> markers = new ArrayList<>();
    private final @NonNull List<LivingEntity> living = new ArrayList<>();
    private final @NonNull SurfaceHistory history = new SurfaceHistory();
    private final @NonNull MapTexture foreground = new MapTexture("health-fill", 256 * 1024, 512, 128);
    private final @NonNull MapTexture background = new MapTexture("health-background", 256 * 1024, 512, 128);
    private final @NonNull MapTexture artwork = new MapTexture("image", 4 * 1024 * 1024, 2048, 2048);
    private @Nullable MapImage image;
    private int imageFrames;
    private @NonNull String revision = "", editor = "", lastEdit = "";
    private @Nullable ClientLevel level;
    private @Nullable SurfaceGrid grid;
    private @Nullable DynamicTexture texture;
    private @NonNull String id = "", dimension = "";
    private boolean visible, dirty, edgeArrows;
    private int zoom = 1, zoomLimit = 1, farPixels, arrows, barWidth, barHeight, texturedLayers;
    private int healthRange, frames, uploads, mapMarkers, worldMarkers, bars, ticks;
    private float lastHealth, lastMaxHealth;

    public void load(@NonNull NbtCompound payload) {
        clear();
        val data = payload.getCompound("map");
        val mc = Minecraft.getInstance();
        val server = mc.getCurrentServer();
        val scope = payload.getString("map-scope", "");
        dimension = payload.getString("map-dimension", "");
        if (server != null && !scope.isEmpty() && !dimension.isEmpty()) {
            val archive = MapArchive.create(mc.gameDirectory.toPath().resolve("neige-engine/map-cache"),
                server.ip, mc.getUser().getProfileId(), scope, dimension, data == null ? "" : data.getString("id", ""),
                SharedConstants.getCurrentVersion().id(), payload.getInt("map-resource-version", 0),
                data == null ? 1 : data.getInt("cache-version", 1));
            history.configure(archive, data != null && data.getBoolean("disk-cache", false));
        }
        if (data == null) return;
        id = data.getString("id", "");
        revision = payload.getString("revision", "");
        updateImage(payload);
        grid = new SurfaceGrid(data.getInt("radius", 24), data.getInt("columns-per-tick", 96));
        zoomLimit = Integer.highestOneBit(Math.clamp(data.getInt("max-zoom", 1), 1, 8));
        edgeArrows = data.getBoolean("edge-arrows", false);
        healthRange = data.getBoolean("health-bars", false) ? Math.clamp(data.getInt("health-range", 24), 1, 48) : 0;
        barWidth = Math.clamp(data.getInt("health-width", 36), 12, 96);
        barHeight = Math.clamp(data.getInt("health-height", 4), 3, 16);
        foreground.configure(data.getString("health-texture", ""));
        background.configure(data.getString("health-background", ""));
        val points = data.getCompound("markers");
        if (points != null) for (val key : points.values().keySet()) {
            val point = points.getCompound(key);
            if (point == null || markers.size() >= 16) continue;
            markers.add(new Marker(point.getString("label", key), new Vec3(
                point.getDouble("x", 0), point.getDouble("y", 0), point.getDouble("z", 0))));
        }
        visible = true;
    }

    private void updateImage(@NonNull NbtCompound payload) {
        val value = payload.getCompound("map-image");
        MapImage next = null;
        try {
            if (value != null) next = MapImage.read(value);
        } catch (IllegalArgumentException ignored) {
            // Ignore an invalid optional layer without losing terrain or markers.
        }
        if (next == null || image == null || !next.texture().equals(image.texture())) {
            artwork.configure(next == null ? "" : next.texture());
        }
        image = next;
        imageFrames = 0;
    }

    public void message(@NonNull String kind, @NonNull String map, @NonNull NbtCompound data) {
        if (!id.equals(map) || !revision.equals(data.getString("revision", ""))) return;
        if (kind.equals("map-image")) {
            updateImage(data);
            return;
        }
        val nonce = data.getString("editor", "");
        if (nonce.isEmpty()) return;
        if (kind.equals("map-align-result")) {
            if (nonce.equals(editor)) {
                editor = "";
                lastEdit = data.getString("result", "");
            }
            return;
        }
        val mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!visible || image == null || level != mc.level || mc.gui.screen() != null || artwork.width == 0) {
            mc.player.sendSystemMessage(Component.literal("请先展开地图，确认图片已加载并关闭其他界面。"));
            return;
        }
        editor = nonce;
        lastEdit = "";
        mc.gui.setScreen(new MapAlignmentScreen(this, image, artwork, nonce));
    }

    boolean editing(@NonNull String nonce) {
        return visible && nonce.equals(editor) && level == Minecraft.getInstance().level && artwork.width > 0;
    }

    void reply(@NonNull String nonce, boolean save, double x, double z) {
        if (!editing(nonce)) return;
        val data = new NbtCompound().putString("revision", revision).putString("editor", nonce).putBoolean("save", save);
        if (save) data.putDouble("offset-x", x).putDouble("offset-z", z);
        NeigeEngineMod.queueResourceAction(new GuiActionPayload("map-align", id, NbtCodec.encode(data)));
    }

    public boolean control(@NonNull String command) {
        if (grid == null) return false;
        switch (command.trim()) {
            case "show" -> visible = true;
            case "hide" -> visible = false;
            case "toggle" -> visible = !visible;
            case "zoom 1", "zoom 2", "zoom 4", "zoom 8" -> {
                int scale = command.trim().charAt(5) - '0';
                if (scale > zoomLimit) return false;
                dirty |= zoom != scale;
                zoom = scale;
                return true;
            }
            default -> { return false; }
        }
        if (!visible) {
            resetView();
            if (!history.hide()) level = null;
            grid = new SurfaceGrid(grid.radius, grid.budget);
        }
        return true;
    }

    public void refresh() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        foreground.release();
        background.release();
        artwork.release();
        editor = "";
        texture = null;
        dirty = true;
    }

    private void resetWorld() {
        resetView();
        history.stop();
        level = null;
    }

    private void resetView() {
        refresh();
        living.clear();
        frames = uploads = mapMarkers = worldMarkers = bars = ticks = 0;
        farPixels = arrows = texturedLayers = 0;
        lastHealth = lastMaxHealth = 0;
    }

    public void clear() {
        resetWorld();
        history.configure(null, false);
        grid = null;
        id = dimension = "";
        revision = editor = lastEdit = "";
        image = null;
        imageFrames = 0;
        zoom = zoomLimit = 1;
        visible = false;
        markers.clear();
    }

    public void tick() {
        if (grid == null) return;
        val mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (level != null) clear();
            return;
        }
        if (!visible) {
            if (level != null && level != mc.level) resetWorld();
            return;
        }
        if (!dimension.isEmpty() && !dimension.equals(mc.level.dimension().identifier().toString())) {
            if (level != null) {
                resetWorld();
                grid = new SurfaceGrid(grid.radius, grid.budget);
            }
            return;
        }
        if (level != mc.level) {
            resetWorld();
            level = mc.level;
            grid = new SurfaceGrid(grid.radius, grid.budget);
            history.start(zoomLimit);
        }
        val player = mc.player;
        dirty |= history.tick(++ticks);
        if (grid.tick(player.getBlockX(), player.getBlockZ(), this::sample)) dirty = true;
        if (healthRange > 0 && ticks % 4 == 1) {
            living.clear();
            level.getEntities(EntityTypeTest.<Entity, LivingEntity>forClass(LivingEntity.class),
                player.getBoundingBox().inflate(healthRange), entity -> entity != player && entity.isAlive()
                    && !entity.isInvisible() && !entity.isSpectator() && entity.distanceToSqr(player) <= healthRange * healthRange,
                living, 32);
            living.sort(Comparator.comparingDouble(player::distanceToSqr));
        }
    }

    private int sample(int x, int z) {
        val chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return 0;
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        val pos = new BlockPos(x, y, z);
        val color = level.isInWorldBounds(pos) ? chunk.getBlockState(pos).getMapColor(level, pos) : MapColor.NONE;
        int value = color == MapColor.NONE ? 0 : color.calculateARGBColor(MapColor.Brightness.NORMAL);
        dirty |= history.record(x, z, value);
        return value;
    }

    private void upload() {
        val image = texture == null ? new NativeImage(NativeImage.Format.RGBA, grid.side, grid.side, false) : texture.getPixels();
        farPixels = 0;
        for (int v = 0; v < grid.side; v++) {
            for (int u = 0; u < grid.side; u++) {
                int dx = (u - grid.radius) * zoom, dz = (v - grid.radius) * zoom;
                int x = grid.x + dx, z = grid.z + dz;
                int color = grid.color(x, z);
                if (color == 0) color = history.color(x, z);
                if (color != 0 && (Math.abs(dx) > grid.radius || Math.abs(dz) > grid.radius)) farPixels++;
                image.setPixel(u, v, color);
            }
        }
        if (texture == null) {
            texture = new DynamicTexture(() -> "Neige Engine surface", image);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        } else texture.upload();
        dirty = false;
        uploads++;
    }

    @NonNull MapView view(int size) {
        return MapView.of(grid.x, grid.z, grid.side, zoom, size);
    }

    void drawMap(@NonNull GuiGraphicsExtractor graphics, int left, int top, int size, int magnify,
                 double x, double z, int alpha) {
        if (dirty) upload();
        int extent = size * magnify;
        graphics.enableScissor(left, top, left + size, top + size);
        try {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + (size - extent) / 2, top + (size - extent) / 2,
                0, 0, extent, extent, grid.side, grid.side, grid.side, grid.side);
            if (image == null || alpha == 0) return;
            artwork.resolve();
            if (artwork.width == 0) return;
            val projection = view(extent);
            double u = size * .5 + projection.pixelX(x), v = size * .5 + projection.pixelY(z);
            double scale = projection.pixelsPerBlock() * image.blocksPerPixel();
            if (u >= size || v >= size || u + scale * artwork.width <= 0 || v + scale * artwork.height <= 0) return;
            val pose = graphics.pose();
            pose.pushMatrix();
            try {
                pose.translate((float) (left + u), (float) (top + v));
                pose.scale((float) scale, (float) scale);
                graphics.blit(RenderPipelines.GUI_TEXTURED, artwork.id, 0, 0, 0, 0, artwork.width, artwork.height,
                    artwork.width, artwork.height, artwork.width, artwork.height, (alpha << 24) | 0xffffff);
                imageFrames++;
            } finally {
                pose.popMatrix();
            }
        } finally {
            graphics.disableScissor();
        }
    }

    public void render(@NonNull GuiGraphicsExtractor graphics, float partial, boolean hud) {
        val mc = Minecraft.getInstance();
        if (!visible || grid == null || level == null || level != mc.level || mc.player == null) return;
        if (!hud) {
            worldLayer(graphics, partial, mc);
            return;
        }
        int size = Math.min(104, Math.min(graphics.guiWidth(), graphics.guiHeight()) / 3);
        int left = 8, top = 8;
        graphics.fill(left - 2, top - 2, left + size + 2, top + size + 2, 0xe5121d26);
        drawMap(graphics, left, top, size, 1, image == null ? 0 : image.x(), image == null ? 0 : image.z(), 255);
        mapMarkers = 0;
        for (val marker : markers) {
            double dx = marker.point.x - (grid.x + 0.5), dz = marker.point.z - (grid.z + 0.5);
            if (Math.abs(dx) > grid.radius * zoom || Math.abs(dz) > grid.radius * zoom || !known(marker)) continue;
            int x = left + size / 2 + (int) Math.round(dx * size / (grid.side * zoom));
            int y = top + size / 2 + (int) Math.round(dz * size / (grid.side * zoom));
            graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xff38220e);
            graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xffffc561);
            mapMarkers++;
        }
        int x = left + size / 2, y = top + size / 2;
        graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xff102433);
        graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xff80ffff);
        graphics.text(mc.font, "N", x - 3, top + 2, 0xffffffff);
        if (zoom > 1) graphics.text(mc.font, "×" + zoom, left + 2, top + size - 10, 0xffffffff);
        frames++;
    }

    private void worldLayer(@NonNull GuiGraphicsExtractor graphics, float partial, @NonNull Minecraft mc) {
        worldMarkers = bars = arrows = texturedLayers = 0;
        for (val marker : markers) {
            val screen = project(mc, marker.point, 96);
            if (screen == null) {
                if (edgeArrows && known(marker)) arrow(graphics, mc, marker.point);
                continue;
            }
            int x = (int) ((1 + screen.x) * graphics.guiWidth() / 2);
            int y = (int) ((1 - screen.y) * graphics.guiHeight() / 2);
            int half = mc.font.width(marker.label) / 2;
            graphics.fill(x - half - 3, y - 6, x + half + 3, y + 6, 0xd0121d26);
            graphics.text(mc.font, marker.label, x - half, y - 4, 0xffffc561);
            worldMarkers++;
        }
        for (int i = 0; i < Math.min(living.size(), 8); i++) {
            val mob = living.get(i);
            if (mob.isRemoved() || !mob.isAlive() || mob.isInvisible() || mob.isSpectator()
                || pers.neige.engine.client.NeigeEngineMod.healthBars().owns(mob)) continue;
            val screen = project(mc, mob.getPosition(partial).add(0, mob.getBbHeight() + 0.22, 0), healthRange);
            if (screen == null) continue;
            int x = (int) ((1 + screen.x) * graphics.guiWidth() / 2);
            int y = (int) ((1 - screen.y) * graphics.guiHeight() / 2);
            lastHealth = mob.getHealth();
            lastMaxHealth = mob.getMaxHealth();
            float ratio = Math.clamp(lastHealth / Math.max(1, lastMaxHealth), 0, 1);
            int left = x - barWidth / 2, top = y - barHeight / 2;
            if (background.draw(graphics, left - 1, top - 1, barWidth + 2, barHeight + 2, barWidth + 2, 0xd0101822)) texturedLayers++;
            if (foreground.draw(graphics, left, top, barWidth, barHeight, Math.round(barWidth * ratio),
                ratio < 0.25 ? 0xffff635b : 0xff4ce297)) texturedLayers++;
            if (mob.getAbsorptionAmount() > 0) graphics.fill(left, top, left
                + Math.round(barWidth * Math.min(1, mob.getAbsorptionAmount() / Math.max(1, lastMaxHealth))), top + 1, 0xffffcc51);
            bars++;
        }
    }

    private boolean known(@NonNull Marker marker) {
        val pos = BlockPos.containing(marker.point);
        return loaded(pos) || history.color(pos.getX(), pos.getZ()) != 0;
    }

    private boolean loaded(@NonNull BlockPos pos) {
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    private void arrow(@NonNull GuiGraphicsExtractor graphics, @NonNull Minecraft mc, @NonNull Vec3 point) {
        val screen = mc.gameRenderer.projectPointToScreen(point);
        if (screen.z >= 0 && screen.z <= 1 && Math.abs(screen.x) <= 1 && Math.abs(screen.y) <= 1) return;
        val camera = mc.gameRenderer.mainCamera();
        val direction = point.subtract(camera.position()).toVector3f();
        float x = -camera.leftVector().dot(direction), y = -camera.upVector().dot(direction);
        if (Math.abs(x) + Math.abs(y) < 0.001f) y = 1;
        float halfW = graphics.guiWidth() / 2f, halfH = graphics.guiHeight() / 2f;
        if (halfW <= 12 || halfH <= 12) return;
        float t = 1 / Math.max(Math.abs(x) / (halfW - 10), Math.abs(y) / (halfH - 10));
        val pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(halfW + x * t, halfH + y * t);
            pose.rotate((float) Math.atan2(y, x));
            for (int i = 0; i <= 4; i++) {
                graphics.fill(2 - i, -i - 1, 6 - i, i + 2, 0xff38220e);
                graphics.fill(3 - i, -i, 5 - i, i + 1, 0xffffc561);
            }
            arrows++;
        } finally {
            pose.popMatrix();
        }
    }

    private @Nullable Vec3 project(@NonNull Minecraft mc, @NonNull Vec3 point, int range) {
        val camera = mc.gameRenderer.mainCamera().position();
        if (camera.distanceToSqr(point) > range * range || !loaded(BlockPos.containing(point))) return null;
        val screen = mc.gameRenderer.projectPointToScreen(point);
        if (!(screen.z >= 0 && screen.z <= 1 && Math.abs(screen.x) <= 1 && Math.abs(screen.y) <= 1)) return null;
        val hit = level.clip(new ClipContext(camera, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(point) < 0.0025 ? screen : null;
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        result.addProperty("active", grid != null);
        result.addProperty("visible", visible);
        result.addProperty("id", id);
        result.addProperty("frames", frames);
        result.addProperty("uploads", uploads);
        result.addProperty("image-width", artwork.width);
        result.addProperty("image-height", artwork.height);
        result.addProperty("image-uploads", artwork.uploads);
        result.addProperty("image-frames", imageFrames);
        result.addProperty("image-fallback", artwork.failed());
        result.addProperty("alignment-result", lastEdit);
        if (image != null) {
            result.addProperty("offset-x", image.x());
            result.addProperty("offset-z", image.z());
        }
        if (Minecraft.getInstance().gui.screen() instanceof MapAlignmentScreen screen) {
            result.add("alignment", screen.state());
        }
        result.addProperty("sampled", grid == null ? 0 : grid.sampled);
        result.addProperty("columns-last-tick", grid == null ? 0 : grid.last);
        result.addProperty("cached-columns", grid == null ? 0 : grid.cached);
        result.addProperty("capacity", grid == null ? 0 : grid.capacity);
        result.addProperty("zoom", zoom);
        result.addProperty("far-pixels", farPixels);
        result.addProperty("edge-arrows", arrows);
        result.addProperty("health-texture-layers", texturedLayers);
        result.addProperty("health-texture-fallback", foreground.failed() || background.failed());
        history.state(result);
        result.addProperty("map-markers", mapMarkers);
        result.addProperty("world-markers", worldMarkers);
        result.addProperty("health-bars", bars);
        result.addProperty("last-health", lastHealth);
        result.addProperty("last-max-health", lastMaxHealth);
        return result;
    }
}
