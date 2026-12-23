package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import pers.neige.engine.client.effect.world.blockbench.LabPbr;
import pers.neige.engine.client.effect.world.blockbench.TextureSheet;
import pers.neige.engine.client.effect.world.blockbench.TextureTimeline;

/** Only the private atlas type participates. Iris owns and closes the textures accepted by its consumer. */
final class PbrTexture extends DynamicTexture {
    private static final @NonNull AtomicInteger LOADS = new AtomicInteger(), FAILURES = new AtomicInteger();
    private static final boolean AVAILABLE = install();
    private final int width, height;
    private final int @NonNull [] normals, specular;

    static boolean available() { return AVAILABLE; }
    static int loads() { return LOADS.get(); }
    static int failures() { return FAILURES.get(); }

    /** Albedo variants share the immutable normal and specular maps. */
    PbrTexture(@NonNull Identifier id, @NonNull NativeImage image, @NonNull PbrTexture source) {
        super(id::toString, image);
        this.getTexture();
        width = source.width;
        height = source.height;
        normals = source.normals;
        specular = source.specular;
    }

    PbrTexture(@NonNull Identifier id, @NonNull NativeImage image, @NonNull TextureSheet sheet) {
        super(id::toString, image);
        // Iris tracks getTexture(), while normal entity submission can use just the view.
        this.getTexture();
        width = sheet.width;
        height = sheet.height;
        normals = new int[width * height];
        specular = new int[width * height];
        Arrays.fill(normals, LabPbr.FLAT);
        Arrays.fill(specular, LabPbr.MATTE);
        for (val tile : sheet.images) {
            if (tile.channels.isEmpty()) continue;
            if (!load(sheet, tile, "labpbr_normal")) {
                load(sheet, tile, "normal");
                load(sheet, tile, "height");
                load(sheet, tile, "ao");
            }
            if (!load(sheet, tile, "labpbr_specular")) load(sheet, tile, "mer");
        }
    }

    private boolean load(@NonNull TextureSheet sheet, TextureSheet.@NonNull Tile tile, @NonNull String kind) {
        val channel = tile.channels.get(kind);
        if (channel == null) return false;
        try (val source = NativeImage.read(channel.png)) {
            if (source.getWidth() != tile.width || source.getHeight() != channel.sourceHeight)
                throw new IOException("material dimensions changed");
            write(tile, source, kind, sheet.directX);
            return true;
        } catch (IOException | RuntimeException badImage) {
            sheet.skipChannel(tile, kind);
            return false;
        }
    }

    private void write(TextureSheet.@NonNull Tile tile, @NonNull NativeImage source, @NonNull String kind, boolean directX) {
        val clock = tile.timeline;
        for (int y = 0; y < tile.height; y++) {
            int row = y, other = y;
            float mix = 0;
            if (clock != null && clock.next() != null) {
                int tick = y / clock.height();
                row = clock.frames()[tick] * clock.height() + y % clock.height();
                other = clock.next()[tick] * clock.height() + y % clock.height();
                mix = clock.mix()[tick];
            }
            row %= source.getHeight();
            other %= source.getHeight();
            for (int x = 0; x < tile.width; x++) {
                int i = (tile.y + y) * width + tile.x + x;
                int pixel = read(source, x, row);
                if (mix != 0) {
                    int next = read(source, x, other);
                    int blended = TextureTimeline.blend(pixel, next, mix);
                    // The metal ID and scattering selectors are categories, not interpolable scalars.
                    pixel = kind.equals("labpbr_specular") ? (blended & 0xffff0000) | (mix < .5f ? pixel : next) & 0xffff : blended;
                }
                switch (kind) {
                    case "normal" -> normals[i] = LabPbr.normal(pixel, directX, normals[i] & 255, normals[i] >>> 24);
                    case "ao" -> normals[i] = normals[i] & 0xffffff00 | pixel >>> 16 & 255;
                    case "height" -> normals[i] = normals[i] & 0x00ffffff | Math.max(1, pixel >>> 16 & 255) << 24;
                    case "mer" -> specular[i] = LabPbr.mer(pixel);
                    case "labpbr_normal" -> normals[i] = pixel;
                    case "labpbr_specular" -> specular[i] = pixel;
                }
            }
        }
    }

    private static int read(@NonNull NativeImage source, int x, int row) {
        return source.getPixel(x, row);
    }

    private void deliver(@NonNull Method method, @NonNull Object consumer, int @NonNull [] data) throws ReflectiveOperationException {
        val image = new NativeImage(NativeImage.Format.RGBA, width, height, false);
        DynamicTexture texture = null;
        try {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++)
                image.setPixel(x, y, data[y * width + x]);
            texture = new DynamicTexture(() -> "Neige Engine PBR", image);
            method.invoke(consumer, texture);
        } catch (ReflectiveOperationException | RuntimeException | Error failure) {
            if (texture == null) image.close();
            else texture.close();
            throw failure;
        }
    }

    private static boolean install() {
        for (val pkg : new String[]{"net.irisshaders.iris.pbr.loader.", "net.irisshaders.iris.texture.pbr.loader."}) {
            try {
                val registry = Class.forName(pkg + "PBRTextureLoaderRegistry");
                val instance = registry.getField("INSTANCE").get(null);
                val loader = Class.forName(pkg + "PBRTextureLoader");
                val consumer = Class.forName(loader.getName() + "$PBRTextureConsumer");
                val type = net.minecraft.client.renderer.texture.AbstractTexture.class;
                val normal = consumer.getMethod("acceptNormalTexture", type);
                val spec = consumer.getMethod("acceptSpecularTexture", type);
                val adapter = Proxy.newProxyInstance(loader.getClassLoader(), new Class<?>[]{loader}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "toString": return "NeigeEngine Blockbench PBR";
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "load":
                            val atlas = (PbrTexture) args[0];
                            try {
                                atlas.deliver(normal, args[2], atlas.normals);
                                atlas.deliver(spec, args[2], atlas.specular);
                                LOADS.incrementAndGet();
                            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                                FAILURES.incrementAndGet();
                            }
                            return null;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
                registry.getMethod("register", Class.class, loader).invoke(instance, PbrTexture.class, adapter);
                return true;
            } catch (ClassNotFoundException absent) {
                // Different Iris generation or vanilla renderer.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
                FAILURES.incrementAndGet();
            }
        }
        return false;
    }
}
