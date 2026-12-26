package pers.neige.engine.client.media.impl;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.NamedNodeMap;
import pers.neige.engine.client.media.MediaFrame;

/** Decodes animated GIF frames and their native frame delays without blocking the render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GifDecoder {
    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 16_777_216L;
    private static final int MAX_FRAMES = 600;

    public static @NonNull List<MediaFrame> decode(@NonNull ResourceManager resources, @NonNull Identifier id)
        throws IOException {
        return decode(resources, id, false);
    }

    public static @NonNull List<MediaFrame> decode(@NonNull ResourceManager resources, @NonNull Identifier id, boolean world)
        throws IOException {
        val resource = resources.getResource(id)
            .orElseThrow(() -> new IOException("GIF resource not found: " + id));
        try (InputStream input = resource.open()) {
            return decodeFrames(input, world);
        }
    }

    public static @NonNull List<MediaFrame> decode(@NonNull InputStream input) throws IOException {
        return decodeFrames(input, false);
    }

    public static @NonNull List<MediaFrame> decodeFrames(@NonNull InputStream input, boolean world) throws IOException {
        val frames = new ArrayList<MediaFrame>();
        decodeEach(input, world, (index, frame) -> { frames.add(frame); return true; });
        return List.copyOf(frames);
    }

    /** A caller may apply backpressure or stop at any complete frame. */
    @FunctionalInterface public interface Sink {
        boolean emit(int index, @NonNull MediaFrame frame) throws IOException;
    }

    public static void decodeEach(@NonNull InputStream input, boolean world, @NonNull Sink sink) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(input)) {
            if (stream == null) throw new IOException("Could not create GIF input stream");
            ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
            try {
                reader.setInput(stream, false, false);
                // A GIF may store even its first image as an offset patch of the logical screen.
                // Validate the actual canvas before allocation and before computing the world budget.
                IIOMetadata info = reader.getStreamMetadata();
                Node descriptor = info == null ? null
                        : child(info.getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
                int canvasWidth = descriptor == null ? reader.getWidth(0)
                        : integer(attribute(descriptor, "logicalScreenWidth"), -1);
                int canvasHeight = descriptor == null ? reader.getHeight(0)
                        : integer(attribute(descriptor, "logicalScreenHeight"), -1);
                validateDimensions(canvasWidth, canvasHeight);
                int frameCount = reader.getNumImages(true);
                if (frameCount < 1 || frameCount > MAX_FRAMES) {
                    throw new IOException("GIF frame count is outside the supported range");
                }
                // A player can have 16 concurrent world effects. Bound decoded ARGB data per world GIF to 64 MiB.
                if (world && (long) canvasWidth * canvasHeight * frameCount > MAX_PIXELS) {
                    throw new IOException("World GIF exceeds decoded pixel budget");
                }

                val canvas = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
                String previousDisposal = "none";
                Rectangle previousBounds = null;
                BufferedImage restoreCanvas = null;
                for (int index = 0; index < frameCount; index++) {
                    if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("GIF playback cancelled");
                    validateDimensions(reader.getWidth(index), reader.getHeight(index));
                    applyDisposal(canvas, previousDisposal, previousBounds, restoreCanvas);
                    val source = reader.read(index);
                    val metadata = metadata(reader.getImageMetadata(index), source, canvasWidth, canvasHeight);
                    restoreCanvas = "restoreToPrevious".equals(metadata.disposal) ? copy(canvas) : null;
                    draw(canvas, source, metadata.left, metadata.top);
                    if (!sink.emit(index, new MediaFrame(canvasWidth, canvasHeight, canvas.getRGB(
                        0, 0, canvasWidth, canvasHeight, null, 0, canvasWidth), metadata.delayNanos))) return;
                    previousDisposal = metadata.disposal;
                    previousBounds = metadata.bounds;
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static void draw(@NonNull BufferedImage canvas, @NonNull BufferedImage source, int left, int top) {
        val graphics = canvas.createGraphics();
        try {
            graphics.setComposite(AlphaComposite.SrcOver);
            boolean fullCanvas = source.getWidth() == canvas.getWidth() && source.getHeight() == canvas.getHeight();
            graphics.drawImage(source, fullCanvas ? 0 : left, fullCanvas ? 0 : top, null);
        } finally {
            graphics.dispose();
        }
    }

    private static void applyDisposal(@NonNull BufferedImage canvas, @NonNull String disposal,
                                      @Nullable Rectangle bounds, @Nullable BufferedImage restoreCanvas) {
        if ("restoreToPrevious".equals(disposal) && restoreCanvas != null) {
            val graphics = canvas.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Src);
                graphics.drawImage(restoreCanvas, 0, 0, null);
            } finally {
                graphics.dispose();
            }
        } else if ("restoreToBackgroundColor".equals(disposal) && bounds != null) {
            val graphics = canvas.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Clear);
                graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            } finally {
                graphics.dispose();
            }
        }
    }

    private static @NonNull BufferedImage copy(@NonNull BufferedImage image) {
        val result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        val graphics = result.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static @NonNull FrameMetadata metadata(@Nullable IIOMetadata metadata, @NonNull BufferedImage source,
                                          int canvasWidth, int canvasHeight) throws IOException {
        int left = 0;
        int top = 0;
        int width = source.getWidth();
        int height = source.getHeight();
        String disposal = "none";
        long delayNanos = 100_000_000L;
        if (metadata != null) {
            Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");
            Node descriptor = child(root, "ImageDescriptor");
            if (descriptor != null) {
                left = integer(attribute(descriptor, "imageLeftPosition"), 0);
                top = integer(attribute(descriptor, "imageTopPosition"), 0);
                width = integer(attribute(descriptor, "imageWidth"), width);
                height = integer(attribute(descriptor, "imageHeight"), height);
            }
            Node control = child(root, "GraphicControlExtension");
            if (control != null) {
                disposal = value(attribute(control, "disposalMethod"), "none");
                int delayCentiseconds = integer(attribute(control, "delayTime"), 10);
                delayNanos = Math.max(10_000_000L, delayCentiseconds * 10_000_000L);
            }
        }
        if (left < 0 || top < 0 || width < 1 || height < 1
            || left + width > canvasWidth || top + height > canvasHeight) {
            throw new IOException("GIF frame bounds are invalid");
        }
        return new FrameMetadata(left, top, width, height, new Rectangle(left, top, width, height), disposal, delayNanos);
    }

    private static void validateDimensions(int width, int height) throws IOException {
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION
            || (long) width * height > MAX_PIXELS) {
            throw new IOException("GIF dimensions are outside the supported range");
        }
    }

    private static @Nullable Node child(@Nullable Node parent, @NonNull String name) {
        for (Node current = parent == null ? null : parent.getFirstChild(); current != null;
             current = current.getNextSibling()) {
            if (name.equals(current.getNodeName())) return current;
        }
        return null;
    }

    private static @Nullable String attribute(@NonNull Node node, @NonNull String name) {
        val attributes = node.getAttributes();
        val value = attributes == null ? null : attributes.getNamedItem(name);
        return value == null ? null : value.getNodeValue();
    }

    private static int integer(@Nullable String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static @NonNull String value(@Nullable String value, @NonNull String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private record FrameMetadata(int left, int top, int width, int height, @NonNull Rectangle bounds,
                                 @NonNull String disposal, long delayNanos) {
    }
}
