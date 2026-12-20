package pers.neige.engine.client.effect.world;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import lombok.val;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.media.impl.GifDecoder;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class WorldMotionTest {
    @Test
    void samplesOnTicksAndFadesAtTheEnd() {
        val path = new TrailPath(new NbtCompound().putInt("sample-ticks", 2).putInt("lifetime-ticks", 6));
        path.sample(0, 0, 1, 0);
        path.sample(1, 0.5, 1, 0);
        assertEquals(1, path.points().size());
        path.sample(2, 1, 1, 0);
        val snapshot = path.points();
        assertEquals(2, snapshot.size());
        assertEquals(0.5f, path.opacity(snapshot.getFirst(), 3));
        assertEquals(0, path.opacity(snapshot.getFirst(), 6));
        for (int tick = 3; tick <= 10; tick++) path.sample(tick, 1, 1, 0);
        assertEquals(1, path.points().size());
        assertEquals(2, snapshot.size());
    }

    @Test
    void longRunsAreBoundedAndTeleportsBreakTheStripImmediately() {
        val path = new TrailPath(new NbtCompound().putInt("sample-ticks", 2).putInt("lifetime-ticks", 10000));
        for (int tick = 0; tick <= 1000; tick++) path.sample(tick, tick, 1, 0);
        assertEquals(128, path.points().size());
        path.sample(1001, 2500, 1, 0);
        assertEquals(1, path.points().size());
        assertEquals(2500, path.points().getFirst().x());
    }

    @Test
    void animatedLocatorMovesWhileItsEntityStaysStillThenFadesToOnePoint() {
        val path = new TrailPath(new NbtCompound().putInt("lifetime-ticks", 4));
        val pose = new Matrix4f();
        for (int tick = 0; tick <= 3; tick++) {
            pose.rotationY(tick * (float) Math.PI / 6).translate(0.625f, 0.25f, 0).translateLocal(0, 0.4f, 0);
            path.sampleLocator(tick, 23_000_000.5, 70, 0, pose);
        }
        val points = path.points();
        assertEquals(4, points.size());
        assertEquals(23_000_001.125, points.getFirst().x(), 1e-6);
        assertEquals(70.65, points.getLast().y(), 1e-6);
        assertEquals(-0.625, points.getLast().z(), 1e-6);
        for (int tick = 4; tick < 20; tick++) path.sampleLocator(tick, 23_000_000.5, 70, 0, pose);
        assertEquals(1, path.points().size());
        assertEquals(4, points.size());
    }

    @Test
    void aSwitchOrTeleportBreaksEvenAdjacentTipsBeforeTheNextSample() {
        val path = new TrailPath(new NbtCompound().putDouble("break-distance", 4).putInt("sample-ticks", 2));
        path.sampleLocator(0, 0, 64, 0, new Matrix4f().translation(2, 0, 0));
        path.sampleLocator(2, 0, 64, 0, new Matrix4f().translation(3, 0, 0));
        assertEquals(2, path.points().size());
        path.sampleLocator(3, 6, 64, 0, new Matrix4f().translation(-3, 0, 0));
        assertEquals(1, path.points().size());
        assertEquals(3, path.points().getFirst().tick());
        path.sampleLocator(5, 6, 64, 0, new Matrix4f().translation(-2, 0, 0));
        assertEquals(2, path.points().size());
        path.reset();
        assertTrue(path.points().isEmpty());
        path.sampleLocator(6, 6, 64, 0, new Matrix4f());
        assertEquals(1, path.points().size());
    }

    @Test
    void wavePropagatesOutwardThenReturnsToGround() {
        val wave = new WaveProfile(new NbtCompound().putInt("radius", 4).putInt("travel-ticks", 20).putInt("lift-ticks", 10));
        assertEquals(0, wave.arc(0, 0));
        assertEquals(1, wave.arc(0, 5));
        assertEquals(0, wave.arc(2, 5));
        assertEquals(0, wave.arc(0, 15));
        assertEquals(1, wave.arc(2, 15));
        assertEquals(1, wave.arc(4, 25));
        assertEquals(0, wave.arc(4, 30));
        assertEquals(8, new WaveProfile(new NbtCompound().putInt("radius", Integer.MAX_VALUE)).radius());
    }

    @Test
    void gifUsesDecodedFramesAndHonorsCancellation() throws IOException {
        try (val input = getClass().getResourceAsStream("/assets/neigeengine/media/test.gif")) {
            assertNotNull(input);
            val bytes = input.readAllBytes();
            val frames = GifDecoder.decodeFrames(new ByteArrayInputStream(bytes), true);
            assertTrue(frames.size() >= 2);
            assertTrue(frames.stream().allMatch(frame -> frame.durationNanos() > 0));
            assertThrows(IOException.class, () -> GifDecoder.decodeFrames(new ByteArrayInputStream(new byte[0]), true));
            try {
                Thread.currentThread().interrupt();
                assertThrows(InterruptedIOException.class, () -> GifDecoder.decodeFrames(new ByteArrayInputStream(bytes), true));
            } finally {
                Thread.interrupted();
            }
        }
    }
}
