package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static pers.neige.engine.client.effect.AnimationClip.number;
import static pers.neige.engine.client.effect.AnimationClip.vector;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.flag;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.text;

/** Each joint gets a contiguous buffer, with one normal and four XYZUV vertices per face. */
@RequiredArgsConstructor
final class Geometry {
    private static final int STRIDE = 23;
    private static final float RAD = (float) (Math.PI / 180);
    private static final @NonNull String[] SIDES = {"west", "north", "east", "south", "up", "down"};
    private static final int[][] CORNERS = {{0, 4, 6, 2}, {1, 0, 2, 3}, {5, 1, 3, 7},
        {4, 5, 7, 6}, {6, 7, 3, 2}, {0, 1, 5, 4}};
    private final @NonNull TextureSheet sheet;
    private final int maxCubes;
    private final boolean boxUv, oldMirror;
    private final @NonNull List<TextureSheet.Tile> tiles = new ArrayList<>();
    private int cubes, first, next;
    private float @NonNull [] data = new float[STRIDE * 6];

    int faceCount() { return tiles.size(); }

    float @NonNull [] bake(@NonNull List<JsonObject> parts, @Nullable Skin skin) throws IOException {
        next = 0;
        for (val part : parts) {
            val origin = vector(part.get("origin"), 0);
            val rotation = vector(part.get("rotation"), 0).mul(RAD);
            val matrix = new Matrix4f().translate(origin).rotateZYX(rotation.z, rotation.y, rotation.x);
            if ("mesh".equals(text(part, "type", "cube"))) mesh(part, matrix, skin);
            else cube(part, matrix.translate(-origin.x, -origin.y, -origin.z));
        }
        return Arrays.copyOf(data, next);
    }

    TextureSheet.Surface @Nullable [] remap(float @NonNull [] buffer) {
        if (sheet.images.size() == 1 && !sheet.animated) return null;
        TextureSheet.Surface[] surfaces = null;
        val cache = new HashMap<TextureSheet.Tile, TextureSheet.Surface>();
        for (int i = 0; i < buffer.length; i += STRIDE) {
            val tile = tiles.get(first++);
            if (tile.timeline != null || tile.emission != null) {
                if (surfaces == null) surfaces = new TextureSheet.Surface[buffer.length / STRIDE];
                val glow = tile.emission;
                surfaces[i / STRIDE] = cache.computeIfAbsent(tile, k -> new TextureSheet.Surface(tile.timeline,
                    (float) tile.frameHeight() / sheet.height, glow == null ? 0 : (float) (glow.x - tile.x) / sheet.width,
                    glow == null ? 0 : (float) (glow.y - tile.y) / sheet.height, glow == null ? null : glow.timeline, glow != null));
            }
            for (int j = i + 6; j < i + STRIDE; j += 5) {
                buffer[j] = (tile.x + inside(buffer[j]) * tile.width) / sheet.width;
                buffer[j+1] = (tile.y + inside(buffer[j+1]) * tile.frameHeight()) / sheet.height;
            }
        }
        return surfaces;
    }

    private static float inside(float uv) {
        if (!(uv >= -0.0001f && uv <= 1.0001f)) throw new IllegalArgumentException("multi-texture UV outside image");
        return Math.max(0.00001f, Math.min(0.99999f, uv));
    }

    private void begin(@NonNull TextureSheet.Material material, @NonNull Vector3f normal) {
        if (tiles.size() >= 6 * maxCubes) throw new IllegalArgumentException("face budget exceeded");
        if (next == data.length) data = Arrays.copyOf(data, data.length * 2);
        tiles.add(material.tile());
        data[next++] = normal.x;
        data[next++] = normal.y;
        data[next++] = normal.z;
    }

    private void vertex(@NonNull Vector3f point, float u, float v, @NonNull TextureSheet.Material material) {
        if (!point.isFinite() || !Float.isFinite(u) || !Float.isFinite(v)) throw new IllegalArgumentException("invalid vertex");
        data[next++] = point.x;
        data[next++] = point.y;
        data[next++] = point.z;
        data[next++] = material.tile().png == null ? .5f : u / material.width();
        data[next++] = material.tile().png == null ? .5f : v / material.height();
    }

    private static boolean enabled(@NonNull JsonObject face) {
        return flag(face, "enabled", true) && (!face.has("texture") || !face.get("texture").isJsonNull());
    }

    private void cube(@NonNull JsonObject part, @NonNull Matrix4f matrix) throws IOException {
        if (++cubes > maxCubes) throw new IllegalArgumentException("cube budget exceeded");
        val from = vector(part.get("from"), 0);
        val to = vector(part.get("to"), 0);
        val extent = new Vector3f(to).sub(from);
        val center = new Vector3f(from).add(to).mul(.5f);
        val half = new Vector3f(extent).mul(.5f);
        float inflate = part.has("inflate") ? number(part.get("inflate")) : 0;
        half.add(inflate, inflate, inflate).mul(vector(part.get("stretch"), 1));
        center.sub(half, from);
        center.add(half, to);
        val points = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            points[i] = matrix.transformPosition(new Vector3f((i & 1) == 0 ? from.x : to.x,
                (i & 2) == 0 ? from.y : to.y, (i & 4) == 0 ? from.z : to.z));
        }
        val faces = part.getAsJsonObject("faces");
        boolean box = flag(part, "box_uv", boxUv);
        val offset = part.getAsJsonArray("uv_offset");
        boolean mirror = flag(part, "mirror_uv", oldMirror && !flag(part, "shade", true));
        for (int i = 0; i < SIDES.length; i++) {
            val face = faces.getAsJsonObject(SIDES[i]);
            if (face == null || !enabled(face)) continue;
            val material = sheet.material(face);
            val uv = face.getAsJsonArray("uv");
            float[] rect = box ? boxRect(i, extent, offset, mirror) : new float[]{
                number(uv.get(0)), number(uv.get(1)), number(uv.get(2)), number(uv.get(3))};
            float angle = face.has("rotation") ? number(face.get("rotation")) : 0;
            if (angle % 90 != 0) throw new IllegalArgumentException("face rotation must be a multiple of 90");
            val indices = CORNERS[i];
            val normal = new Vector3f();
            normal.setComponent(i < 4 ? (i % 2 == 0 ? 0 : 2) : 1, i < 2 || i == 5 ? -1 : 1);
            begin(material, matrix.transformDirection(normal));
            for (int j = 0; j < 4; j++) {
                int k = (j + (int) (angle / 90)) & 3;
                vertex(points[indices[j]], rect[k == 1 || k == 2 ? 2 : 0], rect[k < 2 ? 3 : 1], material);
            }
        }
    }

    private static float @NonNull [] boxRect(int side, @NonNull Vector3f size, @Nullable JsonArray offset, boolean mirror) {
        // Generic Model uses whole pixels for box UVs, even on fractional geometry.
        float w = (float) Math.floor(size.x + 1e-7), h = (float) Math.floor(size.y + 1e-7);
        float d = (float) Math.floor(size.z + 1e-7);
        if (mirror && (side == 0 || side == 2)) side = 2 - side;
        float[] rect = switch (side) {
            case 0 -> new float[]{d+w, d, d+w+d, d+h};
            case 1 -> new float[]{d, d, d+w, d+h};
            case 2 -> new float[]{0, d, d, d+h};
            case 3 -> new float[]{d+w+d, d, d+w+d+w, d+h};
            case 4 -> new float[]{d+w, d, d, 0};
            default -> new float[]{d+2*w, 0, d+w, d};
        };
        if (mirror) {
            float u = rect[0];
            rect[0] = rect[2];
            rect[2] = u;
        }
        if (offset != null) for (int i = 0; i < 4; i++) rect[i] += number(offset.get(i % 2));
        return rect;
    }

    private void mesh(@NonNull JsonObject part, @NonNull Matrix4f matrix, @Nullable Skin skin) throws IOException {
        val points = new HashMap<String, Vector3f>();
        for (val entry : part.getAsJsonObject("vertices").entrySet()) {
            if (points.size() >= 4 * maxCubes * 6) throw new IllegalArgumentException("excessive mesh vertices");
            points.put(entry.getKey(), matrix.transformPosition(vector(entry.getValue(), 0)));
        }
        for (val entry : part.getAsJsonObject("faces").entrySet()) {
            val face = entry.getValue().getAsJsonObject();
            val keys = face.getAsJsonArray("vertices");
            if (!enabled(face) || keys.size() < 3) continue; // Edges have no surface.
            if (keys.size() > 4) throw new IllegalArgumentException("expected triangle or quad");
            val ids = new String[4];
            val corners = new Vector3f[4];
            for (int i = 0; i < 4; i++) {
                ids[i] = keys.get(Math.min(i, keys.size() - 1)).getAsString();
                corners[i] = points.get(ids[i]);
                if (corners[i] == null) throw new IllegalArgumentException("missing mesh vertex");
            }
            // Older projects can store a quad in selection order rather than perimeter order.
            int[] order = QUAD;
            if (keys.size() == 4) {
                if (diagonal(corners[1], corners[2], corners[0], corners[3])) order = BC;
                else if (diagonal(corners[0], corners[1], corners[2], corners[3])) order = AB;
            }
            val origin = corners[order[0]];
            val normal = new Vector3f(corners[order[1]]).sub(origin).cross(new Vector3f(corners[order[2]]).sub(origin));
            if (!normal.normalize().isFinite()) throw new IllegalArgumentException("degenerate mesh face");
            val material = sheet.material(face);
            begin(material, normal);
            val uv = face.getAsJsonObject("uv");
            for (int index : order) {
                if (skin != null) skin.bind(part.get("uuid").getAsString(), ids[index], corners[index], next);
                val pair = uv == null ? null : uv.getAsJsonArray(ids[index]);
                if (pair == null && material.tile().png != null) throw new IllegalArgumentException("missing mesh UV");
                vertex(corners[index], pair == null ? 0 : number(pair.get(0)), pair == null ? 0 : number(pair.get(1)), material);
            }
        }
    }

    private static final int[] QUAD = {0, 1, 2, 3}, BC = {2, 0, 1, 3}, AB = {0, 2, 1, 3};

    private static boolean diagonal(@NonNull Vector3f a, @NonNull Vector3f b, @NonNull Vector3f c, @NonNull Vector3f d) {
        val edge = new Vector3f(b).sub(a);
        return new Vector3f(c).sub(a).cross(edge).dot(new Vector3f(d).sub(a).cross(edge)) < 0;
    }
}
