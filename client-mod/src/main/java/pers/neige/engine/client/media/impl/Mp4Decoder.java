package pers.neige.engine.client.media.impl;

import java.io.IOException;
import org.jcodec.api.PictureWithMetadata;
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

    public static @NonNull MediaFrame toFrame(@Nullable PictureWithMetadata decoded) throws IOException {
        if (decoded == null || decoded.getPicture() == null) throw new IOException("MP4 frame is empty");
        val picture = decoded.getPicture();
        val width = picture.getWidth();
        val height = picture.getHeight();
        if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION
            || (long) width * height > MAX_PIXELS) {
            throw new IOException("MP4 dimensions are outside the supported range");
        }

        var rgb = picture;
        if (picture.getColor() != ColorSpace.RGB) {
            rgb = Picture.create(width, height, ColorSpace.RGB);
            val transform = ColorUtil.getTransform(picture.getColor(), ColorSpace.RGB);
            if (transform == null) throw new IOException("Unsupported MP4 color space: " + picture.getColor());
            transform.transform(picture, rgb);
        }
        val data = rgb.getPlaneData(0);
        val argb = new int[width * height];
        for (int index = 0, pixel = 0; pixel < argb.length; pixel++, index += 3) {
            val red = data[index] & 0xFF;
            val green = data[index + 1] & 0xFF;
            val blue = data[index + 2] & 0xFF;
            argb[pixel] = 0xFF000000 | red << 16 | green << 8 | blue;
        }
        val duration = Math.max(1_000_000L, (long) (decoded.getDuration() * 1_000_000_000L));
        return new MediaFrame(width, height, argb, duration);
    }
}
