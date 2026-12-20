package pers.neige.engine.client.effect.voice;

import com.google.gson.JsonObject;
import java.util.function.Consumer;
import javax.sound.sampled.LineUnavailableException;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.VoicePacket;
import static pers.neige.engine.common.network.VoicePacket.*;

/** The only transition opening a line is an explicit local operation, never a received packet. */
final class VoiceSession {
    interface Device {
        void listen() throws LineUnavailableException;
        @Nullable byte[] capture() throws LineUnavailableException;
        boolean play(@NonNull byte[] frame);
        void stopCapture();
        void close();
    }

    private final @NonNull Device device;
    private final @NonNull Consumer<VoicePacket> send;
    private final boolean simulated;
    private long sequence, membership, lastPacket, heartbeat;
    private boolean joined, inputOpen, muted = true;
    private int sent, received, played, closed, acknowledgements;
    private @NonNull String error = "";
    private @NonNull String group = "";

    VoiceSession(@NonNull Device device, @NonNull Consumer<VoicePacket> send) {
        this.device = device;
        this.send = send;
        simulated = device instanceof Synthetic;
    }

    boolean open() { return membership > 0; }
    boolean muted() { return muted; }
    boolean joined() { return joined; }
    @NonNull String error() { return error; }

    private boolean transmit(byte kind, long id, @Nullable byte[] frame) {
        try {
            send.accept(new VoicePacket(kind, id, ++sequence, frame, kind == JOIN_GROUP ? group : ""));
            return true;
        } catch (RuntimeException disconnected) {
            error = "voice-disconnected";
            close(false);
            return false;
        }
    }

    boolean join(long now) {
        return join(now, "");
    }

    boolean join(long now, @NonNull String selection) {
        if (open() || !selection.isEmpty() && !validGroup(selection)) return false;
        try {
            device.listen();
        } catch (LineUnavailableException | RuntimeException failure) {
            device.close();
            error = "output-unavailable";
            return false;
        }
        error = "";
        group = selection;
        heartbeat = now;
        membership = sequence + 1;
        return transmit(group.isEmpty() ? JOIN : JOIN_GROUP, membership, null);
    }

    void close(boolean notify) {
        if (!open()) return;
        val previous = membership;
        membership = 0;
        group = "";
        joined = inputOpen = false;
        muted = true;
        device.close();
        closed++;
        if (notify) transmit(LEAVE, previous, null);
    }

    void revoke() {
        // A list update can arrive before the server's DENIED response or a pending join's ACK.
        error = "voice-denied";
        close(true);
    }

    boolean microphone(boolean allow) {
        if (!joined || muted == !allow) return false;
        muted = !allow;
        if (muted) release();
        return transmit(allow ? UNMUTE : MUTE, membership, null);
    }

    void release() {
        if (inputOpen) device.stopCapture();
        inputOpen = false;
    }

    boolean capture() {
        if (!joined || muted) return false;
        try {
            val pcm = device.capture();
            inputOpen = true;
            if (pcm == null) return false;
            if (!transmit(FRAME, membership, pcm)) return false;
            sent++;
            return true;
        } catch (LineUnavailableException | RuntimeException failure) {
            device.stopCapture();
            inputOpen = false;
            microphone(false);
            error = "input-unavailable";
            return false;
        }
    }

    void receive(@NonNull byte[] bytes, long now) {
        if (!open()) return;
        val packet = VoicePacket.decode(bytes);
        if (packet == null || packet.membership() != membership || packet.sequence() <= lastPacket) return;
        if (packet.kind() == DENIED) {
            lastPacket = packet.sequence();
            error = "voice-denied";
            close(false);
        } else if (packet.kind() == ACK) {
            joined = true;
            acknowledgements++;
            heartbeat = now;
            lastPacket = packet.sequence();
        } else if (packet.kind() == FRAME && joined) {
            lastPacket = packet.sequence();
            received++;
            try {
                if (device.play(packet.pcm())) played++;
            } catch (RuntimeException failure) {
                error = "output-unavailable";
                close(true);
            }
        }
    }

    void expire(long now) {
        if (open() && now - heartbeat > 5_000_000_000L) {
            error = "voice-timeout";
            close(true);
        }
    }

    @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("simulated", simulated);
        state.addProperty("joined", joined);
        state.addProperty("channel", !joined ? "" : group.isEmpty() ? "nearby" : group);
        state.addProperty("muted", muted);
        state.addProperty("input-open", inputOpen);
        state.addProperty("output-open", open());
        state.addProperty("sent", sent);
        state.addProperty("received", received);
        state.addProperty("acks", acknowledgements);
        state.addProperty("played", played);
        state.addProperty("closed", closed);
        state.addProperty("error", error);
        return state;
    }

    /** Test clients never construct the hardware implementation. A fixed 440 Hz tone goes to a null sink. */
    static final class Synthetic implements Device {
        @Override public void listen() {}
        @Override public void close() {}
        @Override public void stopCapture() {}
        @Override public @NonNull byte[] capture() {
            val frame = new byte[FRAME_BYTES];
            for (int i = 0; i < FRAME_BYTES / 2; i++) {
                int sample = (int) (4096 * Math.sin(2 * Math.PI * 440 * i / SAMPLE_RATE));
                frame[i * 2] = (byte) sample;
                frame[i * 2 + 1] = (byte) (sample >> 8);
            }
            return frame;
        }
        @Override public boolean play(@NonNull byte[] frame) {
            return java.util.Arrays.equals(frame, capture());
        }
    }
}
