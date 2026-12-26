package pers.neige.engine.client.media;

import pers.neige.engine.client.internal.Registration;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jcodec.api.FrameGrab;
import org.jcodec.common.io.FileChannelWrapper;
import org.jcodec.common.io.NIOUtils;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.media.impl.GifDecoder;
import pers.neige.engine.client.media.impl.Mp4Decoder;

/** Owns asynchronous media decoders and their render-thread-owned dynamic textures for one GUI. */
@Getter
public final class MediaManager implements AutoCloseable {
    /** Opt-in, local registration for a specific packaged video. A resource pack
     * cannot select executable code, a command or a decoder by name. */
    @FunctionalInterface
    public interface VideoDecoder {
        boolean play(Path localCopy, java.util.function.BooleanSupplier stopped, FrameConsumer frames)
            throws IOException, InterruptedException;
    }
    @FunctionalInterface
    public interface FrameConsumer {
        void put(MediaFrame frame) throws InterruptedException;
    }
    private static final Map<Identifier, VideoDecoder> VIDEO_DECODERS = new java.util.concurrent.ConcurrentHashMap<>();
    public static @NonNull AutoCloseable registerVideoDecoder(@NonNull Identifier resource, @NonNull VideoDecoder decoder) {
        if (VIDEO_DECODERS.putIfAbsent(resource, decoder) != null) throw new IllegalStateException("Duplicate decoder: " + resource);
        return new Registration(() -> VIDEO_DECODERS.remove(resource, decoder));
    }

    private static final @NonNull AtomicLong IDS = new AtomicLong();
    private static final @NonNull ExecutorService DECODERS =
        Executors.newCachedThreadPool(new MediaThreadFactory());

    private final @NonNull ResourceManager resources;
    private final @NonNull TextureManager textures;
    private final @NonNull Consumer<String> eventSink;
    private final @NonNull Map<String, Player> players = new java.util.LinkedHashMap<>();
    private long packRevision;

    public MediaManager(@NonNull ResourceManager resources, @NonNull TextureManager textures,
                        @NonNull Consumer<String> eventSink) {
        this.resources = resources;
        this.textures = textures;
        this.eventSink = eventSink;
    }

    public @Nullable Identifier texture(@NonNull String componentId, @NonNull String type,
                                        @Nullable String path, boolean loop, boolean autoplay) {
        val pack = NeigeEngineMod.resources();
        if (pack.isReloadInProgress()) return null;
        if (packRevision != pack.getPackRevision()) {
            close();
            packRevision = pack.getPackRevision();
        }
        val resource = resourceId(path);
        if (resource == null) return null;
        val mediaType = type.toLowerCase(java.util.Locale.ROOT);
        val signature = mediaType + "|" + resource + "|" + loop + "|" + autoplay;
        var player = players.get(componentId);
        if (player == null || !signature.equals(player.signature)) {
            if (player != null) player.close();
            player = create(mediaType, resource, signature, loop, autoplay);
            if (player == null) return null;
            players.put(componentId, player);
        }
        return player.render(System.nanoTime());
    }

    public @NonNull String status(@NonNull String componentId) {
        val player = players.get(componentId);
        return player == null ? "none" : player.status;
    }

    public int frameIndex(@NonNull String componentId) {
        val player = players.get(componentId);
        return player == null ? -1 : player.frameIndex;
    }

    @Override
    public void close() {
        for (Player player : new ArrayList<>(players.values())) player.close();
        players.clear();
    }

    private @Nullable Player create(@NonNull String type, @NonNull Identifier resource,
                                    @NonNull String signature, boolean loop, boolean autoplay) {
        return switch (type) {
            case "gif", "animated-gif", "world-gif" -> new GifPlayer(resource, signature, loop, autoplay, type.equals("world-gif"));
            case "stream-gif" -> new StreamingGifPlayer(resource, signature, loop, autoplay);
            case "video", "mp4" -> new Mp4Player(resource, signature, loop, autoplay);
            default -> null;
        };
    }

    private @Nullable Identifier resourceId(@Nullable String rawPath) {
        if (rawPath == null || rawPath.isBlank()) return null;
        String path = rawPath.trim();
        if (path.startsWith("local<->")) path = path.substring("local<->".length());
        if (path.startsWith("url<->") || path.startsWith("base64<->") || path.contains("://")
            || path.contains("..")) return null;
        return Identifier.tryParse(path);
    }

    private abstract class Player implements AutoCloseable {
        protected final @NonNull Identifier resource;
        protected final @NonNull String signature;
        protected final @NonNull Identifier textureId = Identifier.fromNamespaceAndPath(
            "neigeengine", "media/runtime_" + IDS.incrementAndGet());
        protected volatile @NonNull String status = "loading";
        protected volatile boolean closed;
        protected volatile int frameIndex = -1;
        private @Nullable DynamicTexture texture;
        private @Nullable MediaFrame uploaded;

        private Player(@NonNull Identifier resource, @NonNull String signature) {
            this.resource = resource;
            this.signature = signature;
        }

        protected abstract @Nullable MediaFrame currentFrame(long now);

        protected abstract void stop();

        protected void fail(@Nullable Throwable error) {
            if (closed) return;
            status = "error";
            String kind = error == null ? "unknown" : error.getClass().getSimpleName();
            String message = error == null || error.getMessage() == null ? "" : error.getMessage()
                .replace('\n', ' ').replace('\r', ' ').replace(':', '_');
            if (message.length() > 96) message = message.substring(0, 96);
            val detail = "media-error:" + resource.getPath() + ":" + kind
                + (message.isEmpty() ? "" : ":" + message);
            Minecraft.getInstance().execute(() -> {
                if (!closed) eventSink.accept(detail);
            });
        }

        private @Nullable Identifier render(long now) {
            if (closed) return null;
            MediaFrame frame;
            try {
                frame = currentFrame(now);
                if (frame == null) return null;
                if (texture == null || uploaded == null
                    || texture.getPixels().getWidth() != frame.width()
                    || texture.getPixels().getHeight() != frame.height()) {
                    if (texture != null) textures.release(textureId);
                    NativeImage image = image(frame);
                    texture = new DynamicTexture(() -> "Neige Engine media " + textureId, image);
                    textures.register(textureId, texture);
                } else if (uploaded != frame) {
                    NativeImage image = texture.getPixels();
                    write(image, frame);
                    texture.upload();
                }
                uploaded = frame;
                status = "ready";
                return textureId;
            } catch (Throwable error) {
                fail(error);
                return null;
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            stop();
            if (texture != null) textures.release(textureId);
            texture = null;
            uploaded = null;
        }

        private @NonNull NativeImage image(@NonNull MediaFrame frame) {
            val image = new NativeImage(NativeImage.Format.RGBA, frame.width(), frame.height(), false);
            write(image, frame);
            return image;
        }

        private void write(@NonNull NativeImage image, @NonNull MediaFrame frame) {
            val pixels = frame.argb();
            for (int y = 0; y < frame.height(); y++) {
                for (int x = 0; x < frame.width(); x++) image.setPixel(x, y, pixels[y * frame.width() + x]);
            }
        }
    }

    private final class GifPlayer extends Player {
        private final boolean loop;
        private final boolean autoplay;
        private volatile @NonNull List<MediaFrame> frames = List.of();
        private volatile long startedAt;
        private final @NonNull Future<?> task;

        private GifPlayer(@NonNull Identifier resource, @NonNull String signature, boolean loop, boolean autoplay, boolean world) {
            super(resource, signature);
            this.loop = loop;
            this.autoplay = autoplay;
            task = DECODERS.submit(() -> {
                try {
                    val decoded = GifDecoder.decode(resources, resource, world);
                    startedAt = System.nanoTime();
                    frames = decoded;
                } catch (Throwable error) {
                    fail(error);
                }
            });
        }

        @Override
        protected @Nullable MediaFrame currentFrame(long now) {
            val values = frames;
            if (values.isEmpty()) return null;
            if (!autoplay || values.size() == 1) {
                frameIndex = 0;
                return values.get(0);
            }
            long total = values.stream().mapToLong(MediaFrame::durationNanos).sum();
            if (total < 1) return values.get(0);
            long elapsed = Math.max(0, now - startedAt);
            if (loop) elapsed %= total;
            else elapsed = Math.min(elapsed, total - 1);
            for (int index = 0; index < values.size(); index++) {
                MediaFrame frame = values.get(index);
                if (elapsed < frame.durationNanos()) {
                    frameIndex = index;
                    return frame;
                }
                elapsed -= frame.durationNanos();
            }
            frameIndex = values.size() - 1;
            return values.get(values.size() - 1);
        }

        @Override
        protected void stop() {
            task.cancel(true);
        }
    }

    /** Keeps a bounded number of decoded frames alive for long GUI tutorials. */
    private final class StreamingGifPlayer extends Player {
        private record Item(int index, MediaFrame value) {}
        private final BlockingQueue<Item> frames = new ArrayBlockingQueue<>(2);
        private final Future<?> task;
        private long nextAt;
        private MediaFrame current;

        private StreamingGifPlayer(Identifier resource, String signature, boolean loop, boolean autoplay) {
            super(resource, signature);
            task = DECODERS.submit(() -> {
                try {
                    Resource file = resources.getResource(resource)
                            .orElseThrow(() -> new IOException("GIF resource not found: " + resource));
                    do {
                        try (InputStream input = file.open()) {
                            GifDecoder.decodeEach(input, false, (index, frame) -> {
                                if (closed || Thread.currentThread().isInterrupted()) return false;
                                try {
                                    frames.put(new Item(index, frame));
                                    return autoplay;
                                } catch (InterruptedException stop) {
                                    Thread.currentThread().interrupt();
                                    return false;
                                }
                            });
                        }
                    } while (autoplay && loop && !closed && !Thread.currentThread().isInterrupted());
                } catch (Throwable error) {
                    if (!closed) fail(error);
                }
            });
        }

        @Override protected @Nullable MediaFrame currentFrame(long now) {
            // Poll only, with a bounded catch-up after pausing or changing window size.
            for (int left = 3; left > 0 && (current == null || now >= nextAt); left--) {
                Item next = frames.poll();
                if (next == null) break;
                if (current == null) nextAt = now;
                frameIndex = next.index;
                current = next.value;
                nextAt += current.durationNanos();
            }
            return current;
        }

        @Override protected void stop() {
            task.cancel(true);
            frames.clear();
            current = null;
        }
    }

    private final class Mp4Player extends Player {
        private static final int QUEUE_SIZE = 4;
        private final boolean loop;
        private final boolean autoplay;
        private final @NonNull BlockingQueue<QueueItem> queue = new ArrayBlockingQueue<>(QUEUE_SIZE);
        private final @NonNull Future<?> task;
        private @Nullable MediaFrame current;
        private long frameStarted;

        private Mp4Player(@NonNull Identifier resource, @NonNull String signature, boolean loop, boolean autoplay) {
            super(resource, signature);
            this.loop = loop;
            this.autoplay = autoplay;
            task = DECODERS.submit(this::decode);
        }

        private void decode() {
            Path temporary = null;
            try {
                temporary = Files.createTempFile("neige-engine-video-", ".mp4");
                Resource media = resources.getResource(resource)
                    .orElseThrow(() -> new IOException("MP4 resource not found: " + resource));
                try (InputStream input = media.open()) {
                    Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                }
                VideoDecoder provider = VIDEO_DECODERS.get(resource);
                do {
                    if (closed) break;
                    boolean[] emitted = {false};
                    FrameConsumer frames = frame -> {
                        queue.put(new QueueItem(frame, false));
                        emitted[0] = true;
                    };
                    boolean handled = provider != null && provider.play(temporary, () -> closed, frames);
                    if (!handled && emitted[0]) throw new IOException("Video decoder declined after emitting frames");
                    if (!handled && !closed) {
                        try (FileChannelWrapper channel = NIOUtils.readableChannel(temporary.toFile())) {
                            FrameGrab grab = FrameGrab.createFrameGrab(channel);
                            Mp4Decoder.play(grab, () -> closed, (pts, frame) -> frames.put(frame));
                        }
                    }
                    if (!closed && !emitted[0]) throw new IOException("Video decoder emitted no frames");
                    if (loop && !closed) queue.put(new QueueItem(null, true));
                } while (loop && !closed);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Throwable error) {
                fail(error);
            } finally {
                if (temporary != null) try { Files.deleteIfExists(temporary); }
                catch (IOException ignored) { }
            }
        }

        @Override
        protected @Nullable MediaFrame currentFrame(long now) {
            while (true) {
                if (current == null) {
                    QueueItem next = queue.poll();
                    if (next == null) return null;
                    if (next.end) continue;
                    current = next.frame;
                    frameStarted = now;
                    frameIndex++;
                    status = "ready";
                }
                if (!autoplay) return current;
                if (now - frameStarted < current.durationNanos()) return current;
                QueueItem next = queue.poll();
                if (next == null) return current;
                frameStarted += current.durationNanos();
                if (next.end) {
                    current = null;
                    frameStarted = now;
                    frameIndex = -1;
                    continue;
                }
                current = next.frame;
                frameIndex++;
            }
        }

        @Override
        protected void stop() {
            task.cancel(true);
        }

        private record QueueItem(@Nullable MediaFrame frame, boolean end) {
        }
    }

    private static final class MediaThreadFactory implements ThreadFactory {
        private final @NonNull AtomicLong ids = new AtomicLong();

        @Override
        public @NonNull Thread newThread(@NonNull Runnable runnable) {
            Thread thread = new Thread(runnable, "neige-engine-media-" + ids.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
