package pers.neige.engine.client.effect.voice;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import static pers.neige.engine.common.network.VoicePacket.*;

/** A short hardware buffer with non-blocking, one-frame reads and writes on the client tick. */
final class VoiceLines implements VoiceSession.Device {
    private static final @NonNull AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    private @Nullable TargetDataLine input;
    private @Nullable SourceDataLine output;

    @Override public void listen() throws LineUnavailableException {
        output = AudioSystem.getSourceDataLine(FORMAT);
        output.open(FORMAT, FRAME_BYTES * 4);
        output.start();
    }

    @Override public @Nullable byte[] capture() throws LineUnavailableException {
        if (input == null) {
            input = AudioSystem.getTargetDataLine(FORMAT);
            input.open(FORMAT, FRAME_BYTES * 4);
            input.start();
        }
        if (input.available() < FRAME_BYTES) return null;
        val bytes = new byte[FRAME_BYTES];
        return input.read(bytes, 0, bytes.length) == bytes.length ? bytes : null;
    }

    @Override public boolean play(@NonNull byte[] frame) {
        return output != null && output.available() >= frame.length && output.write(frame, 0, frame.length) == frame.length;
    }

    @Override public void stopCapture() {
        if (input == null) return;
        input.close();
        input = null;
    }

    @Override public void close() {
        try {
            stopCapture();
        } finally {
            if (output != null) output.close();
            output = null;
        }
    }
}
