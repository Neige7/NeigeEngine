package pers.neige.engine.client.map;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import lombok.NonNull;
import lombok.val;

/** A single bounded FIFO orders disconnect saves, revocations and subsequent reads. */
record MapArchive(@NonNull Path root, @NonNull UUID scope, @NonNull UUID key) {
    private static final int MAGIC = 0x4e454d01;
    static final int MAX_BYTES = 28 + SurfaceAtlas.MAX_TILES * (8 + 256 * 4);
    static final int MAX_FILES = 24;
    private static final @NonNull Pattern FILE = Pattern.compile("[0-9a-f-]{36}\\.[0-9a-f-]{36}\\.map");
    private static final @NonNull ThreadPoolExecutor IO = new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(16), task -> {
            val thread = new Thread(task, "NeigeEngine map cache");
            thread.setDaemon(true);
            return thread;
        });
    record Loaded(@NonNull SurfaceAtlas atlas, @NonNull String status) {}

    static @NonNull MapArchive create(@NonNull Path root, @NonNull String address, @NonNull UUID player,
                                      @NonNull String world, @NonNull String dimension, @NonNull String map,
                                      @NonNull String game, int resourceVersion, int version) {
        val scope = identity(address + "\0" + player + "\0" + world + "\0" + dimension);
        return new MapArchive(root, scope, identity(scope + "\0" + map + "\0" + game + "\0" + resourceVersion + "\0" + version));
    }

    private static @NonNull UUID identity(@NonNull String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
    }

    @NonNull Path file() {
        return root.resolve(scope + "." + key + ".map");
    }

    private static <T> @NonNull CompletableFuture<T> queue(@NonNull Supplier<T> work, @NonNull T rejected) {
        try {
            return CompletableFuture.supplyAsync(work, IO).exceptionally(error -> rejected);
        } catch (RejectedExecutionException busy) {
            return CompletableFuture.completedFuture(rejected);
        }
    }

    @NonNull CompletableFuture<Loaded> load() {
        val fallback = new Loaded(new SurfaceAtlas(), "read-failed");
        return queue(() -> {
            val path = file();
            if (Files.notExists(path)) return new Loaded(new SurfaceAtlas(), "empty");
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return fallback;
            try (val stream = Files.newInputStream(path)) {
                val bytes = stream.readNBytes(MAX_BYTES + 1);
                if (bytes.length < 28 || bytes.length > MAX_BYTES) throw new IOException("Invalid length");
                val crc = new CRC32();
                crc.update(bytes, 0, bytes.length - 4);
                val input = new DataInputStream(new ByteArrayInputStream(bytes));
                if (input.readInt() != MAGIC || input.readLong() != key.getMostSignificantBits()
                    || input.readLong() != key.getLeastSignificantBits()) throw new IOException("Wrong map");
                val atlas = SurfaceAtlas.read(input);
                if (input.readInt() != (int) crc.getValue() || input.read() != -1) throw new IOException("Invalid checksum");
                return new Loaded(atlas, "loaded");
            } catch (IOException invalid) {
                return fallback;
            }
        }, fallback);
    }

    private static boolean owned(@NonNull Path path) {
        return FILE.matcher(path.getFileName().toString()).matches() && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
    }

    @NonNull CompletableFuture<Boolean> purge() {
        return queue(() -> {
            if (Files.notExists(root)) return true;
            try (val files = Files.list(root)) {
                for (val entry : files.filter(MapArchive::owned).filter(p -> p.getFileName().toString().startsWith(scope + ".")).toList()) {
                    Files.deleteIfExists(entry);
                }
                return true;
            } catch (IOException failure) {
                return false;
            }
        }, false);
    }

    @NonNull CompletableFuture<Boolean> save(@NonNull SurfaceAtlas atlas) {
        val copy = atlas.snapshot();
        return queue(() -> {
            try {
                Files.createDirectories(root);
                val target = file();
                try (val files = Files.list(root)) {
                    val victims = files.filter(MapArchive::owned).filter(p -> !p.equals(target))
                        .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                        .skip(MAX_FILES - 1).toList();
                    for (val path : victims) Files.deleteIfExists(path);
                }
                val bytes = new ByteArrayOutputStream();
                val output = new DataOutputStream(bytes);
                output.writeInt(MAGIC);
                output.writeLong(key.getMostSignificantBits());
                output.writeLong(key.getLeastSignificantBits());
                copy.write(output);
                val crc = new CRC32();
                crc.update(bytes.toByteArray());
                output.writeInt((int) crc.getValue());
                val temp = Files.createTempFile(root, "surface-", ".tmp");
                try {
                    Files.write(temp, bytes.toByteArray());
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
                return true;
            } catch (IOException failure) {
                return false;
            }
        }, false);
    }
}
