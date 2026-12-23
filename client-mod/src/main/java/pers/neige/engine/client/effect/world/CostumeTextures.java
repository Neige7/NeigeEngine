package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.world.blockbench.TextureSheet;
import pers.neige.engine.common.item.CostumeCommand;

/** Owned by ItemModels. Decode and upload only on client ticks, never in the geometry callback. */
final class CostumeTextures {
    private static final int MAX_PIXELS = 8 * 1024 * 1024;
    private static final int MAX_VARIANTS = 64;
    private record Key(ModelView view, RgbDye dye) {}
    private record Variant(Identifier id, int slot, int pixels) {}
    private final Map<Key, Variant> live = new LinkedHashMap<>();
    private final Map<CostumeCommand, Key> bindings = new IdentityHashMap<>();
    private final Set<Key> failed = new HashSet<>();
    private final Set<Key> pending = new LinkedHashSet<>();
    private final BitSet slots = new BitSet();
    private int pixels;
    boolean dirty;

    int size() { return live.size(); }

    @Nullable Identifier texture(@Nullable CostumeCommand layer) {
        var variant = live.get(bindings.get(layer));
        return variant == null ? null : variant.id();
    }

    void clear() {
        live.values().forEach(this::release);
        live.clear();
        bindings.clear();
        failed.clear();
        pending.clear();
        dirty = true;
    }

    private void release(Variant variant) {
        Minecraft.getInstance().getTextureManager().release(variant.id());
        pixels -= variant.pixels();
        slots.clear(variant.slot());
    }

    void tick(Collection<Map<String, CostumeCommand>> targets, Map<String, ModelView> views) {
        if (dirty) {
            dirty = false;
            bindings.clear();
            pending.clear();
            for (var layers : targets) for (var layer : layers.values()) {
                if (layer.dyes().isEmpty()) continue;
                var view = views.get(layer.view());
                if (view == null || view.mask.isBlank() || !(view.asset instanceof BedrockModel)) continue;
                var dye = RgbDye.from(layer.dyes());
                if (RgbDye.NONE.equals(dye)) continue;
                var key = new Key(view, dye);
                bindings.put(layer, key);
                pending.add(key);
            }
            live.entrySet().removeIf(entry -> {
                if (pending.contains(entry.getKey())) return false;
                release(entry.getValue());
                return true;
            });
            failed.retainAll(pending);
            pending.removeAll(live.keySet());
            pending.removeAll(failed);
        }
        if (pending.isEmpty() || live.size() >= MAX_VARIANTS) return;
        var it = pending.iterator();
        var key = it.next();
        it.remove();
        try {
            var variant = create(key);
            if (variant != null) live.put(key, variant);
        } catch (IOException | RuntimeException error) {
            failed.add(key);
            org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("Costume mask fallback for {}: {}",
                key.view().id, error.getClass().getSimpleName());
        }
    }

    private Variant create(Key key) throws IOException {
        var view = key.view();
        var model = (BedrockModel) view.asset;
        var atlas = model.atlas();
        if (atlas == null) {
            try (var base = png(model.texture().toString())) {
                return upload(key, base, new TextureSheet.Region(0, 0, base.getWidth(), base.getHeight(), base.getHeight()), null);
            }
        }
        var region = atlas.regions.get(view.maskIndex);
        var base = atlas.original.getPixels();
        if (region == null || base == null) throw new IOException("missing source texture");
        return upload(key, base, region, atlas.original instanceof PbrTexture pbr ? pbr : null);
    }

    private @Nullable Variant upload(Key key, NativeImage input, TextureSheet.Region region,
                                     @Nullable PbrTexture pbr) throws IOException {
        int width = input.getWidth(), height = input.getHeight();
        int cost = width * height * (pbr == null ? 1 : 3);
        if (cost > MAX_PIXELS - pixels) return null;
        int slot = slots.nextClearBit(0);
        var id = Identifier.fromNamespaceAndPath("neigeengine", "runtime/costume/" + slot);
        try (var mask = png(key.view().mask)) {
            if (mask.getWidth() != region.width() || mask.getHeight() != region.frameHeight())
                throw new IOException("mask must match a single frame");
            var output = new NativeImage(NativeImage.Format.RGBA, width, height, false);
            DynamicTexture texture = null;
            try {
                input.copyRect(output, 0, 0, 0, 0, width, height, false, false);
                for (int y = 0; y < region.height(); y++) {
                    int py = region.y() + y, row = y % region.frameHeight();
                    for (int x = 0; x < region.width(); x++) {
                        int px = region.x() + x;
                        int dyed = key.dye().apply(input.getPixel(px, py), mask.getPixel(x, row));
                        output.setPixel(px, py, dyed);
                    }
                }
                texture = pbr == null ? new DynamicTexture(id::toString, output) : new PbrTexture(id, output, pbr);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            } catch (RuntimeException | Error failure) {
                if (texture == null) output.close();
                else texture.close();
                throw failure;
            }
        }
        slots.set(slot);
        pixels += cost;
        return new Variant(id, slot, cost);
    }

    private static NativeImage png(String path) throws IOException {
        var bytes = BedrockModel.bytes(path);
        var header = ByteBuffer.wrap(bytes);
        if (bytes.length < 33 || header.getLong() != 0x89504E470D0A1A0AL || header.getInt() != 13
            || header.getInt() != 0x49484452) throw new IOException("invalid PNG");
        int width = header.getInt(), height = header.getInt();
        if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > MAX_PIXELS)
            throw new IOException("invalid dimensions");
        return NativeImage.read(bytes);
    }
}
