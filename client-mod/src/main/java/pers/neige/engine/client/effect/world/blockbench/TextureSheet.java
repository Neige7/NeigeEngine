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
        public final int width, height;
        public int x, y;

        private Tile(byte @Nullable [] png) {
            this.png = png;
            if (png == null) {
                width = height = 1;
                return;
            }
            val header = ByteBuffer.wrap(png);
            if (png.length < 33 || header.getLong() != 0x89504E470D0A1A0AL || header.getInt() != 13
                || header.getInt() != 0x49484452) throw new IllegalArgumentException("expected PNG texture");
            width = header.getInt();
            height = header.getInt();
            if (width < 1 || width > EDGE || height < 1 || height > EDGE) {
                throw new IllegalArgumentException("texture dimensions must be 1..4096");
            }
        }
    }

    record Material(@NonNull Tile tile, float width, float height) {}
    private final @NonNull JsonArray textures;
    private final @NonNull String resource, override;
    private final @NonNull BlockbenchProject.PngSource source;
    private final boolean oldPaths;
    private final float uvWidth, uvHeight;
    private final @NonNull Map<String, Integer> byUuid = new HashMap<>();
    private final @NonNull Map<Integer, Material> materials = new HashMap<>();
    public final @NonNull List<Tile> images = new ArrayList<>();
    public int width, height;
    private int bytes, area;

    TextureSheet(@NonNull JsonObject model, @NonNull String resource, @NonNull String override,
                 @NonNull BlockbenchProject.PngSource source, boolean oldPaths) {
        this.resource = resource;
        this.override = override;
        this.source = source;
        this.oldPaths = oldPaths;
        textures = array(model, "textures");
        for (int i = 0; i < textures.size(); i++) {
            val uuid = text(textures.get(i).getAsJsonObject(), "uuid", "");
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
        Tile tile;
        if (!override.isEmpty() && !images.isEmpty()) {
            tile = images.get(0);
        } else {
            if (images.size() >= 32) throw new IllegalArgumentException("over 32 textures");
            val png = !override.isEmpty() ? source.read(override) : index < 0 ? null : image(entry);
            tile = new Tile(png);
            bytes += png == null ? 0 : png.length;
            area += tile.width * tile.height;
            if (bytes > BlockbenchProject.MAX_BYTES || area > AREA) throw new IllegalArgumentException("texture budget exceeded");
            images.add(tile);
        }
        val material = new Material(tile, size(entry, "uv_width", uvWidth), size(entry, "uv_height", uvHeight));
        materials.put(index, material);
        return material;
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
