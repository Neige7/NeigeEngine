package pers.neige.engine.client.effect.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;

/** Optional, model-local attachments. All vectors are in model pixels until the final item submission. */
record PlayerRig(@Nullable Hand right, @Nullable Hand left, int anchors) {
    private static final float RAD = (float) (Math.PI / 180);
    private static final Set<String> PROFILE = Set.of("version", "anchors", "right", "left");
    private static final Set<String> ANCHOR = Set.of("bone", "locator", "offset", "rotation");
    private static final Set<String> HAND = Set.of("anchor", "items");
    private static final Set<String> PLACEMENT = Set.of("grip", "rotation", "scale", "support", "draw_ticks");

    boolean hasHands() { return right != null || left != null; }

    record Anchor(String id, @Nullable String bone, @Nullable String locator, Vector3f offset,
                  @Nullable Vector3f rotation) {}
    record Hand(String anchor, Map<String, Item> items) {
        @Nullable Placement select(String id, boolean active) {
            val item = items.get(id);
            return item == null ? null : active && item.using != null ? item.using : item.hold;
        }
    }
    record Item(Placement hold, @Nullable Placement using) {}

    // The grip and optional string contact are measured AFTER the third-person item display transform.
    record Placement(Vector3f grip, Quaternionf rotation, float scale, @Nullable Vector3f span, float drawTicks) {
        @Nullable Matrix4f apply(Matrix4f palm, @Nullable Matrix4f other, float ticks) {
            if (!palm.isFinite() || palm.determinant3x3() == 0) return null;
            palm.rotate(rotation).scale(scale);
            if (span != null && other != null && other.isFinite() && ticks > 0) {
                float weight = Math.min(1, ticks / drawTicks);
                // Work relative to the palm so actor scale and parent transforms are applied only once.
                val target = other.getTranslation(new Vector3f());
                new Matrix4f(palm).invertAffine().transformPosition(target);
                float ratio = target.length() / span.length();
                if (Float.isFinite(ratio) && ratio > .0001f) {
                    val turn = new Quaternionf().rotationTo(span, target);
                    if (weight < 1) turn.set(new Quaternionf().slerp(turn, weight));
                    palm.rotate(turn);
                    // Stretch along the string only. In particular the limbs keep their transverse size.
                    float k = (Math.max(.5f, Math.min(2f, ratio)) - 1) * weight / span.lengthSquared();
                    float x = span.x, y = span.y, z = span.z;
                    palm.mul(new Matrix4f().m00(1+k*x*x).m11(1+k*y*y).m22(1+k*z*z)
                        .m01(k*x*y).m10(k*x*y).m02(k*x*z).m20(k*x*z).m12(k*y*z).m21(k*y*z));
                }
            }
            palm.translate(-grip.x, -grip.y, -grip.z);
            return palm.isFinite() ? palm : null;
        }
    }

    static PlayerRig read(JsonObject data, Predicate<Anchor> install, Predicate<String> exists, Consumer<String> warn) {
        if (!PROFILE.containsAll(data.keySet()) || !data.has("version") || AnimationClip.number(data.get("version")) != 1)
            throw new IllegalArgumentException("Invalid rig profile");
        int count = 0;
        if (data.has("anchors")) {
            val aliases = data.getAsJsonObject("anchors");
            if (aliases.size() > 32) throw new IllegalArgumentException("Too many anchors");
            for (val entry : aliases.entrySet()) {
                val id = entry.getKey();
                try {
                    val row = entry.getValue().getAsJsonObject();
                    if (!ANCHOR.containsAll(row.keySet()) || row.has("bone") == row.has("locator"))
                        throw new IllegalArgumentException("Expected one rig source");
                    val spec = new Anchor(name(id), row.has("bone") ? name(row.get("bone")) : null,
                        row.has("locator") ? name(row.get("locator")) : null,
                        row.has("offset") ? vector(row.get("offset"), 256) : new Vector3f(),
                        row.has("rotation") ? vector(row.get("rotation"), 360).mul(RAD) : null);
                    if (install.test(spec)) count++;
                    else warn.accept("anchors." + id);
                } catch (RuntimeException invalid) {
                    warn.accept("anchors." + id);
                }
            }
        }
        return new PlayerRig(hand(data, "right", exists, warn), hand(data, "left", exists, warn), count);
    }

    private static @Nullable Hand hand(JsonObject data, String side, Predicate<String> exists, Consumer<String> warn) {
        if (!data.has(side)) return null;
        try {
            val hand = data.getAsJsonObject(side);
            val id = name(hand.get("anchor"));
            if (!HAND.containsAll(hand.keySet()) || !exists.test(id)) throw new IllegalArgumentException("Missing palm");
            if (!hand.has("items")) return new Hand(id, Map.of());
            val rows = hand.getAsJsonObject("items");
            if (rows.size() > 64) throw new IllegalArgumentException("Too many items");
            val items = new HashMap<String, Item>();
            for (val row : rows.entrySet()) {
                try {
                    val key = name(row.getKey());
                    val item = row.getValue().getAsJsonObject();
                    if (!key.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !Set.of("hold", "using").containsAll(item.keySet()))
                        throw new IllegalArgumentException("Invalid rig item");
                    items.put(key, new Item(placement(item.getAsJsonObject("hold")),
                        item.has("using") ? placement(item.getAsJsonObject("using")) : null));
                } catch (RuntimeException invalid) {
                    warn.accept(side + ".items." + row.getKey());
                }
            }
            return new Hand(id, Map.copyOf(items));
        } catch (RuntimeException invalid) {
            warn.accept(side + ".anchor");
            return null;
        }
    }

    private static Placement placement(JsonObject data) {
        if (!PLACEMENT.containsAll(data.keySet())) throw new IllegalArgumentException("Invalid placement");
        val grip = vector(data.get("grip"), 64);
        val rotation = data.has("rotation") ? vector(data.get("rotation"), 360).mul(RAD) : new Vector3f();
        float scale = data.has("scale") ? AnimationClip.number(data.get("scale")) : 1;
        float ticks = data.has("draw_ticks") ? AnimationClip.number(data.get("draw_ticks")) : 1;
        val span = data.has("support") ? vector(data.get("support"), 64).sub(grip) : null;
        if (scale < .125f || scale > 4 || ticks < 1 || ticks > 200 ||
            (span == null ? data.has("draw_ticks") : span.lengthSquared() < .0001f))
            throw new IllegalArgumentException("Invalid grip or support");
        return new Placement(grip, new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x), scale, span, ticks);
    }

    private static Vector3f vector(JsonElement data, float limit) {
        if (data == null || !data.isJsonArray()) throw new IllegalArgumentException("Expected XYZ");
        val p = AnimationClip.vector(data, 0);
        if (Math.abs(p.x) > limit || Math.abs(p.y) > limit || Math.abs(p.z) > limit)
            throw new IllegalArgumentException("Rig point out of bounds");
        return p;
    }

    private static String name(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected a name");
        return name(value.getAsString());
    }

    private static String name(String value) {
        if (value.isBlank() || value.length() > 128 || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid rig name");
        return value;
    }
}
