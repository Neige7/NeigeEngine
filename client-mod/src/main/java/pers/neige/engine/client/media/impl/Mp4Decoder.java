package pers.neige.engine.client.media.impl;

import java.io.IOException;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.function.BooleanSupplier;
import org.jcodec.api.PictureWithMetadata;
import org.jcodec.api.FrameGrab;
import org.jcodec.codecs.h264.H264Utils;
import java.nio.ByteBuffer;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.ColorUtil;
import org.jcodec.scale.Transform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.media.MediaFrame;

/** Converts JCodec's decoded MP4 pictures into ARGB frames usable by Minecraft textures. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Mp4Decoder {
    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 16_777_216L;

    @FunctionalInterface
    public interface Source {
        @Nullable PictureWithMetadata next() throws IOException;
    }

    @FunctionalInterface
    public interface Sink {
        void accept(double timestamp, @NonNull MediaFrame frame) throws InterruptedException;
    }

    private record Pending(double timestamp, long index, MediaFrame frame) {}

    /** H.264 decodes reference pictures ahead of intervening B-frames. Keep a
     * bounded look-ahead, flushing continuous presentation timestamps immediately.
     * Convert before the grabber can reuse the planes. */
    public static void play(@NonNull Source input, @NonNull BooleanSupplier stopped, @NonNull Sink output)
        throws IOException, InterruptedException {
        play(input, stopped, output, false);
    }

    public static void play(@NonNull FrameGrab grab, @NonNull BooleanSupplier stopped, @NonNull Sink output)
        throws IOException, InterruptedException {
        play(grab::getNativeFrameWithMetadata, stopped, output, limited709(grab));
    }

    private static boolean limited709(FrameGrab grab) {
        // The MP4 video track exposes the H.264 parameter sets as Annex B.
        // readSPS can remove escapes in place. Leave the decoder's copy alone.
        try {
            var privateData = grab.getVideoTrack().getMeta().getCodecPrivate();
            if (privateData == null || privateData.remaining() > 65536) return false;
            var copy = ByteBuffer.allocate(privateData.remaining()).put(privateData.duplicate()).flip();
            for (var raw : H264Utils.getRawSPS(copy)) {
                var vui = H264Utils.readSPS(raw).getVuiParams();
                if (vui != null && vui.colourDescriptionPresentFlag)
                    return !vui.videoFullRangeFlag && vui.matrixCoefficients == 1;
            }
        } catch (RuntimeException ignored) {
            // Metadata is optional. Other matrix types retain JCodec's transform.
        }
        return false;
    }

    private static void play(Source input, BooleanSupplier stopped, Sink output, boolean rec709)
        throws IOException, InterruptedException {
        var pending = new PriorityQueue<>(Comparator.comparingDouble(Pending::timestamp).thenComparingLong(Pending::index));
        double expected = 0;
        long index = 0, bytes = 0;
        while (!stopped.getAsBoolean()) {
            PictureWithMetadata picture = input.next();
            if (picture != null) {
                var frame = toFrame(picture, rec709);
                double pts = picture.getTimestamp();
                if (!Double.isFinite(pts)) pts = expected;
                pending.add(new Pending(pts, index++, frame));
                bytes += 4L * frame.argb().length;
            }
            while (!pending.isEmpty() && !stopped.getAsBoolean()) {
                Pending first = pending.peek();
                if (picture != null && first.timestamp() > expected + 0.00001
                    && pending.size() <= 8 && bytes <= 64L * 1024 * 1024) break;
                pending.remove();
                bytes -= 4L * first.frame().argb().length;
                output.accept(first.timestamp(), first.frame());
                expected = first.timestamp() + first.frame().durationNanos() * 1e-9;
            }
            if (picture == null) return;
        }
    }

    public static @NonNull MediaFrame toFrame(@Nullable PictureWithMetadata decoded) throws IOException {
        return toFrame(decoded, false);
    }

    private static int clip(int channel) {
        return Math.max(0, Math.min(255, (channel + 8192) >> 14));
    }

    static @NonNull MediaFrame toFrame(@Nullable PictureWithMetadata decoded, boolean rec709) throws IOException {
        if (decoded == null || decoded.getPicture() == null) throw new IOException("MP4 frame is empty");
        val picture = decoded.getPicture();
        val codedWidth = picture.getWidth();
        val codedHeight = picture.getHeight();
        val width = picture.getCroppedWidth();
        val height = picture.getCroppedHeight();
        val left = picture.getCrop() == null ? 0 : picture.getCrop().getX();
        val top = picture.getCrop() == null ? 0 : picture.getCrop().getY();
        if (codedWidth < 1 || codedHeight < 1 || codedWidth > MAX_DIMENSION || codedHeight > MAX_DIMENSION
            || (long) codedWidth * codedHeight > MAX_PIXELS || width < 1 || height < 1
            || left < 0 || top < 0 || width > codedWidth - left || height > codedHeight - top) {
            throw new IOException("MP4 dimensions are outside the supported range");
        }

        long durationNanos = Math.max(1_000_000L, (long) (decoded.getDuration() * 1_000_000_000L));
        if (rec709 && picture.getColor() == ColorSpace.YUV420 && (codedWidth & 1) == 0 && (codedHeight & 1) == 0) {
            byte[][] planes = picture.getData();
            val pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                int lum = (top + y) * codedWidth + left;
                int row = ((top + y) >> 1) * (codedWidth >> 1);
                for (int x = 0; x < width; x++) {
                    int chroma = row + ((left + x) >> 1);
                    int v = planes[2][chroma], u = planes[1][chroma];
                    int base = 19077 * (planes[0][lum + x] + 112);
                    pixels[y * width + x] = 0xFF000000 | clip(base + 29372 * v) << 16
                        | clip(base - 3494 * u - 8731 * v) << 8 | clip(base + 34610 * u);
                }
            }
            return new MediaFrame(width, height, pixels, durationNanos);
        }
        var rgb = picture;
        if (picture.getColor() != ColorSpace.RGB) {
            rgb = Picture.create(codedWidth, codedHeight, ColorSpace.RGB);
            val transform = ColorUtil.getTransform(picture.getColor(), ColorSpace.RGB);
            if (transform == null) throw new IOException("Unsupported MP4 color space: " + picture.getColor());
            transform.transform(picture, rgb);
        }
        val data = rgb.getPlaneData(0);
        val argb = new int[width * height];
        // JCodec 0.2.x represents unsigned channel levels as signed bytes biased by 128.
        for (int y = 0; y < height; y++) {
            int index = ((top + y) * codedWidth + left) * 3;
            for (int x = 0; x < width; x++, index += 3) {
                val red = data[index] + 128;
                val green = data[index + 1] + 128;
                val blue = data[index + 2] + 128;
                argb[y * width + x] = 0xFF000000 | red << 16 | green << 8 | blue;
            }
        }
        return new MediaFrame(width, height, argb, durationNanos);
    }
}
