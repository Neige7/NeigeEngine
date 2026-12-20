package pers.neige.engine.client.effect.camera;

import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;

/** Local commands only. Server resource paths resolve under distinct assets/ and files/ subtrees. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CameraDraftFiles {
    private static final int LIMIT = 256 * 1024;
    private static final @NonNull Set<String> FIELDS = Set.of("tick", "x", "y", "z", "yaw", "pitch", "roll", "fov-scale");

    static boolean valid(@NonNull String name) {
        return name.matches("[a-zA-Z0-9_-]{1,48}") && !name.matches("(?i)con|prn|aux|nul|com[0-9]|lpt[0-9]");
    }

    private static @NonNull Path file(@NonNull Path game, @NonNull String name, boolean create) throws IOException {
        if (!valid(name)) throw new IllegalArgumentException("Camera draft name");
        var directory = game.toRealPath();
        for (val part : List.of("neige-engine", "resources", "camera-drafts")) {
            directory = directory.resolve(part);
            if (create && Files.notExists(directory, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(directory);
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || !directory.equals(directory.toRealPath())) {
                throw new IOException("Invalid camera draft directory");
            }
        }
        return directory.resolve(name + ".json");
    }

    static void export(@NonNull Path game, @NonNull String name, @NonNull NbtCompound snapshot) throws IOException {
        val data = new GsonBuilder().setPrettyPrinting().create().toJson(snapshot.toJava()).getBytes(StandardCharsets.UTF_8);
        if (data.length > LIMIT) throw new IllegalArgumentException("Camera draft size");
        val target = file(game, name, true);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) throw new FileAlreadyExistsException(name);
        // Publish a finished file in one step. A racing writer must never replace another draft.
        val temp = Files.createTempFile(target.getParent(), "camera-", ".tmp");
        try {
            Files.write(temp, data, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            try {
                Files.createLink(target, temp);
            } catch (FileAlreadyExistsException occupied) {
                throw occupied;
            } catch (IOException | UnsupportedOperationException unavailable) {
                // Some local filesystems cannot create hard links. Keep exclusive-create semantics.
                Files.write(target, data, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static @NonNull CameraDraft load(@NonNull Path game, @NonNull String name) throws IOException {
        val path = file(game, name, false);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a camera draft");
        final byte[] data;
        try (val input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            data = input.readNBytes(LIMIT + 1);
        }
        if (data.length > LIMIT) throw new IllegalArgumentException("Camera draft size");
        try (val reader = new JsonReader(new StringReader(StandardCharsets.UTF_8.newDecoder()
            .decode(ByteBuffer.wrap(data)).toString()))) {
            reader.setStrictness(Strictness.STRICT);
            val points = new ArrayList<Map<String, Number>>();
            val seen = new HashSet<String>();
            int duration = 0;
            reader.beginObject();
            while (reader.hasNext()) {
                val key = reader.nextName();
                if (!seen.add(key)) throw new IllegalArgumentException("Duplicate camera field");
                switch (key) {
                    case "space" -> {
                        if (!"world".equals(reader.nextString())) throw new IllegalArgumentException("Camera space");
                    }
                    case "smooth" -> {
                        if (reader.nextBoolean()) throw new IllegalArgumentException("Camera interpolation");
                    }
                    case "duration-ticks" -> duration = integer(reader);
                    case "path" -> {
                        reader.beginArray();
                        while (reader.hasNext()) {
                            if (points.size() >= 512) throw new IllegalArgumentException("Camera path size");
                            points.add(point(reader));
                        }
                        reader.endArray();
                    }
                    default -> throw new IllegalArgumentException("Unknown camera field");
                }
            }
            reader.endObject();
            if (seen.size() != 4 || reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Camera draft");
            return CameraDraft.restored(points, duration);
        } catch (IOException | IllegalStateException malformed) {
            throw new IllegalArgumentException("Camera draft data", malformed);
        }
    }

    private static int integer(@NonNull JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.NUMBER) throw new IllegalArgumentException("Camera tick");
        return Integer.parseInt(reader.nextString());
    }

    private static @NonNull Map<String, Number> point(@NonNull JsonReader reader) throws IOException {
        val point = new LinkedHashMap<String, Number>();
        reader.beginObject();
        while (reader.hasNext()) {
            val key = reader.nextName();
            if (!FIELDS.contains(key) || point.containsKey(key) || reader.peek() != JsonToken.NUMBER) {
                throw new IllegalArgumentException("Invalid camera point");
            }
            if ("tick".equals(key)) point.put(key, integer(reader));
            else point.put(key, reader.nextDouble());
        }
        reader.endObject();
        if (point.size() != FIELDS.size()) throw new IllegalArgumentException("Incomplete camera point");
        return point;
    }
}
