package pers.neige.engine.client.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.resource.ResourceHash;

/** Confirm only verified definitions and keep them available until disconnect. */
@RequiredArgsConstructor
public final class GuiTemplateCache {
    private final @NonNull Path directory;
    private final @NonNull Map<String, NbtCompound> templates = new HashMap<>();

    public @NonNull NbtCompound available(@Nullable NbtList offered) {
        val hashes = new NbtCompound();
        if (offered == null) return hashes;
        for (val entry : offered.values()) {
            val hash = entry.asString("");
            if (!hash.matches("[0-9a-f]{64}")) continue;
            if (!templates.containsKey(hash)) {
                val path = directory.resolve(hash + ".nbt");
                try {
                    if (!Files.isRegularFile(path) || Files.size(path) > NbtCodec.MAX_BYTES) continue;
                    templates.put(hash, verified(hash, Files.readAllBytes(path)));
                } catch (IOException ignored) {
                    // A missing or damaged cache entry will be sent with the next open.
                    continue;
                }
            }
            hashes.putBoolean(hash, true);
        }
        return hashes;
    }

    public @NonNull GuiData open(@NonNull NbtCompound data) throws IOException {
        val hash = data.getString("definition-hash", "");
        if (hash.isEmpty()) return GuiData.fromNbt(data);
        if (data.contains("definition")) {
            val bytes = data.getByteArray("definition");
            templates.put(hash, verified(hash, bytes));
            try {
                Files.createDirectories(directory);
                Files.write(directory.resolve(hash + ".nbt"), bytes);
            } catch (IOException ignored) {
                // A read-only cache still supports repeat opens in this connection.
            }
        }
        val template = templates.get(hash);
        if (template == null) throw new IOException("Unconfirmed GUI definition");
        val full = new NbtCompound();
        template.values().forEach(full::putTag);
        if (!full.contains("title")) full.putString("title", full.getString("id", ""));
        for (val key : java.util.List.of("id", "session", "overlay", "variables", "slots")) {
            if (data.contains(key)) full.putTag(key, data.get(key));
        }
        return GuiData.fromNbt(full);
    }

    private static @NonNull NbtCompound verified(@NonNull String hash, byte @NonNull [] bytes) throws IOException {
        if (!ResourceHash.sha256(bytes).equals(hash)) throw new IOException("GUI definition hash mismatch");
        val tag = NbtCodec.decode(bytes);
        if (tag.contains("session") || tag.contains("variables") || tag.contains("slots") || tag.contains("overlay")) {
            throw new IOException("GUI definition contains instance state");
        }
        return tag;
    }
}
