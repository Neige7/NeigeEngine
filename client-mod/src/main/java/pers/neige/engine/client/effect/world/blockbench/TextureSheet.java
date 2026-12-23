package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.array;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.text;

/** Plans one texture per project. Never dereferences editor paths, URLs, or files on the host. */
public final class TextureSheet {
    private static final @NonNull String PNG = "data:image/png;base64,";
    private static final int EDGE = 4096;
    private static final int AREA = 8 * 1024 * 1024;
    public static final class Tile {
        public final byte @Nullable [] png;
        public final int width, sourceHeight;
        public int height;
        public int x, y;
        public @Nullable TextureTimeline timeline;
        public @Nullable Tile emission, merColor;
        public final @NonNull Map<String, Tile> channels = new HashMap<>();

        private Tile(byte @Nullable [] png) {
            this.png = png;
            if (png == null) {
                width = height = sourceHeight = 1;
                return;
            }
            val header = ByteBuffer.wrap(png);
            if (png.length < 33 || header.getLong() != 0x89504E470D0A1A0AL || header.getInt() != 13
                || header.getInt() != 0x49484452) throw new IllegalArgumentException("expected PNG texture");
            width = header.getInt();
            sourceHeight = height = header.getInt();
            if (width < 1 || width > EDGE || height < 1 || height > EDGE) {
                throw new IllegalArgumentException("texture dimensions must be 1..4096");
            }
        }

        int frameHeight() { return timeline == null ? height : timeline.height(); }
    }

    /** No encoded images are retained by the renderer. */
    public record Surface(@Nullable TextureTimeline timeline, float step, float glowU, float glowV,
                          @Nullable TextureTimeline glowTimeline, boolean glow) {
        public float offset(int tick, boolean emissive) {
            val clock = emissive ? glowTimeline : timeline;
            return (emissive ? glowV : 0) + (clock == null ? 0 : step * clock.frame(tick));
        }
    }

    record Material(@NonNull Tile tile, float width, float height) {}
    public record Region(int x, int y, int width, int height, int frameHeight) {}

    /** Only keep the packed rectangles, never the encoded project images. */
    public Map<Integer, Region> colorRegions() {
        var regions = new HashMap<Integer, Region>();
        materials.forEach((index, material) -> {
            var tile = material.tile();
            if (tile.png != null) regions.put(index, new Region(tile.x, tile.y, tile.width, tile.height, tile.frameHeight()));
        });
        return Map.copyOf(regions);
    }
    private final @NonNull JsonArray textures;
    private final @NonNull String resource, override;
    private final @NonNull BlockbenchProject.PngSource source;
    private final boolean oldPaths;
    private final float uvWidth, uvHeight;
    private final @NonNull Map<String, Integer> byUuid = new HashMap<>();
    private final @NonNull Map<Integer, Material> materials = new HashMap<>();
    private final @NonNull Map<String, JsonObject> masks = new HashMap<>();
    private final @NonNull Map<String, Map<String, JsonObject>> channels = new HashMap<>();
    private final @NonNull List<String> warnings;
    public boolean animated, emissive;
    public boolean pbr;
    public final boolean directX;
    public final @NonNull List<Tile> images = new ArrayList<>();
    public int width, height;
    private int bytes, area, mapBytes, mapArea;

    TextureSheet(@NonNull JsonObject model, @NonNull String resource, @NonNull String override,
                 @NonNull BlockbenchProject.PngSource source, boolean oldPaths, @NonNull List<String> warnings) {
        this.warnings = warnings;
        this.resource = resource;
        this.override = override;
        this.source = source;
        this.oldPaths = oldPaths;
        val meta = model.getAsJsonObject("meta");
        directX = meta != null && text(meta, "model_format", "").contains("bedrock");
        textures = array(model, "textures");
        for (int i = 0; i < textures.size(); i++) {
            val entry = textures.get(i).getAsJsonObject();
            val uuid = text(entry, "uuid", "");
            val group = text(entry, "group", "");
            val channel = text(entry, "pbr_channel", "");
            if (!group.isBlank() && switch (channel) {
                case "normal", "height", "mer", "ao", "labpbr_normal", "labpbr_specular" -> true;
                default -> false;
            }) channels.computeIfAbsent(group, k -> new HashMap<>()).putIfAbsent(channel, entry);
            if (!group.isBlank() && ("emissive".equals(channel) || "mer".equals(channel))) {
                if ("emissive".equals(channel)) masks.put(group, entry);
                else masks.putIfAbsent(group, entry);
            }
            if (!uuid.isBlank() && byUuid.put(uuid, i) != null) {
                throw new IllegalArgumentException("duplicate texture UUID");
            }
        }
        val resolution = model.getAsJsonObject("resolution");
        uvWidth = size(resolution, "width", 16);
        uvHeight = size(resolution, "height", 16);
    }

    private static float size(@Nullable JsonObject entry, @NonNull String key, float fallback) {
        if (entry == null || !entry.has(key)) return fallback;
        float value = entry.get(key).getAsFloat();
        if (!(value > 0 && value <= 65536)) throw new IllegalArgumentException("invalid texture UV size");
        return value;
    }

    @NonNull Material material(@NonNull JsonObject face) throws IOException {
        val value = face.get("texture");
        int index = -1;
        if (value != null && !value.isJsonNull() && !value.getAsJsonPrimitive().isBoolean()) {
            val ref = value.getAsString();
            val mapped = value.getAsJsonPrimitive().isNumber() ? null : byUuid.get(ref);
            index = mapped == null ? Integer.parseInt(ref) : mapped;
            if (index < 0 || index >= textures.size()) throw new IllegalArgumentException("missing texture index");
        }
        val cached = materials.get(index);
        if (cached != null) return cached;
        val entry = index < 0 ? new JsonObject() : textures.get(index).getAsJsonObject();
        float u = size(entry, "uv_width", uvWidth), v = size(entry, "uv_height", uvHeight);
        Tile tile;
        if (!override.isEmpty() && !images.isEmpty()) {
            tile = images.get(0);
        } else {
            val png = !override.isEmpty() ? source.read(override) : index < 0 ? null : image(entry);
            tile = new Tile(png);
            if (png != null) {
                try { tile.timeline = TextureTimeline.read(entry, tile.width, tile.height, u, v); }
                catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException error) {
                    warn(index, "frame_order/frame_time (using first frame)");
                    tile.timeline = TextureTimeline.read(new JsonObject(), tile.width, tile.height, u, v);
                    if (tile.timeline != null) tile.timeline = new TextureTimeline(tile.timeline.height(), new int[]{0}, null, null);
                }
            }
            add(tile, index);
            val mask = masks.get(text(entry, "group", ""));
            if (override.isEmpty() && mask != null && "color".equals(text(entry, "pbr_channel", "color"))) {
                try {
                    val glow = new Tile(image(mask));
                    if (glow.width != tile.width || (glow.height != tile.sourceHeight && glow.height != tile.frameHeight())) {
                        throw new IllegalArgumentException("mask size");
                    }
                    if ("mer".equals(text(mask, "pbr_channel", ""))) glow.merColor = tile;
                    if (glow.height == tile.sourceHeight || glow.merColor != null) glow.timeline = tile.timeline;
                    if (glow.merColor != null) glow.height = tile.sourceHeight;
                    add(glow, index);
                    tile.emission = glow;
                    emissive = true;
                } catch (IOException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException error) {
                    warn(index, "emissive/mer (missing or invalid mask)");
                }
            }
            val maps = channels.get(text(entry, "group", ""));
            if (override.isEmpty() && maps != null && "color".equals(text(entry, "pbr_channel", "color"))) {
                for (val map : maps.entrySet()) {
                    try {
                        if (map.getValue() == mask) {
                            if (tile.emission != null) tile.channels.put(map.getKey(), tile.emission);
                            continue;
                        }
                        val extra = new Tile(image(map.getValue()));
                        int size = extra.width * extra.sourceHeight;
                        if (extra.width != tile.width || (extra.sourceHeight != tile.sourceHeight && extra.sourceHeight != tile.frameHeight())
                            || mapBytes + extra.png.length > BlockbenchProject.MAX_BYTES || mapArea + size > AREA) {
                            throw new IllegalArgumentException("invalid map size or budget");
                        }
                        mapBytes += extra.png.length;
                        mapArea += size;
                        tile.channels.put(map.getKey(), extra);
                    } catch (IOException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException error) {
                        warn(index, map.getKey() + " (invalid material map or budget)");
                    }
                }
                pbr |= !tile.channels.isEmpty();
            }
        }
        val material = new Material(tile, u, v);
        materials.put(index, material);
        return material;
    }

    private void warn(int index, @NonNull String field) {
        if (warnings.size() < 32) warnings.add("textures[" + index + "]." + field);
    }

    public void skipChannel(@NonNull Tile tile, @NonNull String name) {
        for (val entry : materials.entrySet()) {
            if (entry.getValue().tile() == tile) warn(entry.getKey(), name + " (PNG decoding failed)");
        }
    }

    /** Called only if native decoding failed after packing. A base image is always required. */
    public boolean skipMask(@NonNull Tile mask) {
        for (val entry : materials.entrySet()) {
            val base = entry.getValue().tile();
            if (base.emission != mask) continue;
            base.channels.values().remove(mask);
            base.emission = null;
            emissive = images.stream().anyMatch(t -> t.emission != null);
            warn(entry.getKey(), "emissive/mer (PNG decoding failed)");
            return true;
        }
        return false;
    }

    private void add(@NonNull Tile tile, int index) {
        if (images.size() >= 32) throw new IllegalArgumentException("over 32 textures");
        val clock = tile.timeline;
        if (clock != null && clock.next() != null) {
            int rows = clock.frames().length * clock.height();
            if (rows <= EDGE && (long) rows * tile.width + area <= AREA) tile.height = rows;
            else {
                warn(index, "frame_interpolate (atlas budget, using discrete frames)");
                tile.timeline = new TextureTimeline(clock.height(), clock.frames(), null, null);
            }
        }
        int size = tile.png == null ? 0 : tile.png.length;
        int pixels = tile.width * Math.max(tile.height, tile.sourceHeight);
        if (bytes + size > BlockbenchProject.MAX_BYTES || area + pixels > AREA) throw new IllegalArgumentException("texture budget exceeded");
        bytes += size;
        area += pixels;
        animated |= tile.timeline != null;
        images.add(tile);
    }

    private byte @NonNull [] image(@NonNull JsonObject entry) throws IOException {
        val embedded = text(entry, "source", "");
        if (embedded.startsWith(PNG)) return Base64.getDecoder().decode(embedded.substring(PNG.length()));
        val relative = text(entry, "relative_path", "");
        val path = relative.isBlank() ? text(entry, "name", "") : relative;
        if (!path.endsWith(".png") || path.startsWith("/") || !path.matches("[a-z0-9._/-]+")) {
            throw new IllegalArgumentException("expected embedded PNG or relative resource path");
        }
        int colon = resource.indexOf(':');
        val name = resource.substring(colon + 1);
        val base = oldPaths && !relative.isBlank() ? name + "/" : name.substring(0, name.lastIndexOf('/') + 1);
        val parts = new ArrayDeque<String>();
        for (val part : (base + path).split("/")) {
            if (part.equals("..")) {
                if (parts.isEmpty()) throw new IllegalArgumentException("texture outside namespace");
                parts.removeLast();
            } else if (!part.isEmpty() && !part.equals(".")) parts.add(part);
        }
        return source.read(resource.substring(0, colon + 1) + String.join("/", parts));
    }

    void pack() {
        images.sort(Comparator.comparingInt((Tile tile) -> tile.height).reversed());
        int widest = images.stream().mapToInt(tile -> tile.width).max().orElseThrow();
        for (int limit = Math.max(widest, (int) Math.ceil(Math.sqrt(area))); ; limit = Math.min(EDGE, limit * 2)) {
            width = height = 0;
            int x = 0, y = 0;
            for (val tile : images) {
                if (x + tile.width > limit) { y = height; x = 0; }
                tile.x = x;
                tile.y = y;
                x += tile.width;
                width = Math.max(width, x);
                height = Math.max(height, y + tile.height);
            }
            if (height <= EDGE && width * height <= AREA) return;
            if (limit == EDGE) throw new IllegalArgumentException("texture sheet exceeds 4096 or 8 Mi pixels");
        }
    }
}
