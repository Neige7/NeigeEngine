package pers.neige.engine.client.resource;

import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.resource.ResourceDescriptor;
import pers.neige.engine.common.resource.ResourceHash;
import pers.neige.engine.common.resource.ResourceManifest;

/** Persistent client cache and resource-pack bridge for NeigeEngine resources. */
@Getter
public final class ClientResourceManager {
    static final @NonNull String PACK_ID = "neigeengine-local-resources";
    private static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;
    private final @NonNull Map<String, ResourceDescriptor> manifest = new ConcurrentHashMap<>();
    private final @NonNull Map<String, String> packageHashes = new ConcurrentHashMap<>();
    private final @NonNull Map<String, ChunkSet> chunks = new ConcurrentHashMap<>();
    private final @NonNull List<String> history = new ArrayList<>();
    private volatile boolean packRegistered;
    private volatile @NonNull String lastError = "";
    private volatile @NonNull String manifestFingerprint = "";
    private final @NonNull Set<String> missing = new HashSet<>();
    private final @NonNull Set<String> developmentAssets = new HashSet<>();
    private long generation;
    private boolean applied;
    private final @NonNull Map<String, String> pending = new ConcurrentHashMap<>();
    private volatile long manifestsReceived;
    private volatile long requestsSent;
    private volatile long filesStored;
    private volatile boolean reloadInProgress;
    private volatile long packRevision;
    private boolean reloadQueued;
    private boolean sessionSelection;
    private boolean locallyRemoved;

    public void registerPackFinder(@NonNull AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        event.addRepositorySource(consumer -> {
            val root = resourceRoot();
            try {
                ensurePackMetadata(root);
                val pack = PackFactory.create(root, sessionSelection, () -> {
                    if (!sessionSelection || Minecraft.getInstance().options.resourcePacks.contains(PACK_ID)) return null;
                    // Keep a stable snapshot for background loaders that outlive this connection.
                    val visible = new HashSet<>(manifest.keySet());
                    visible.removeAll(missing);
                    visible.addAll(developmentAssets);
                    return visible;
                });
                if (pack != null) {
                    consumer.accept(pack);
                    packRegistered = true;
                }
            } catch (Throwable error) {
                fail("pack-register:" + error.getClass().getSimpleName());
            }
        });
    }

    public void registerCommand(@NonNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<CommandSourceStack>literal("neigeengine")
            .then(com.mojang.brigadier.builder.LiteralArgumentBuilder.<CommandSourceStack>literal("resources")
                .then(com.mojang.brigadier.builder.LiteralArgumentBuilder.<CommandSourceStack>literal("refresh")
                    .executes(context -> {
                        refresh();
                        return 1;
                    }))));
    }

    public void disconnect() {
        resetManifest();
        locallyRemoved = false;
    }

    /** Removing only a temporary pack leaves the saved list unchanged, so vanilla skips its reload. */
    public void onPackScreenClosed(@NonNull ScreenEvent.Closing event) {
        if (!sessionSelection || !(event.getScreen() instanceof PackSelectionScreen)) return;
        if (Minecraft.getInstance().getResourcePackRepository().getSelectedIds().contains(PACK_ID)) return;
        sessionSelection = false;
        locallyRemoved = true;
        if (packLoaded()) reloadPack();
    }

    public void resetManifest() {
        generation++;
        applied = false;
        missing.clear();
        reloadQueued = false;
        pending.clear();
        chunks.clear();
        manifest.clear();
        packageHashes.clear();
        manifestFingerprint = "";
        lastError = "";
        val minecraft = Minecraft.getInstance();
        if (releasePack(minecraft)) minecraft.reloadResourcePacks();
    }

    // Only change the in-memory selection for this pack. Never save options or override a user's own selection.
    private boolean releasePack(@NonNull Minecraft minecraft) {
        if (!sessionSelection) return false;
        sessionSelection = false;
        if (minecraft.options.resourcePacks.contains(PACK_ID)) return false;
        if (minecraft.getResourcePackRepository().removePack(PACK_ID)) return true;
        locallyRemoved = true;
        return packLoaded();
    }

    private void selectPack(@NonNull Minecraft minecraft) {
        val repository = minecraft.getResourcePackRepository();
        boolean selected = repository.getSelectedIds().contains(PACK_ID);
        if (sessionSelection && !selected) {
            locallyRemoved = true;
            sessionSelection = false;
        }
        val server = minecraft.getCurrentServer();
        if (manifestFingerprint.isEmpty() || server == null || server.getResourcePackStatus() != ServerData.ServerPackStatus.ENABLED) {
            releasePack(minecraft);
        } else if (!selected && !locallyRemoved) {
            sessionSelection = repository.addPack(PACK_ID);
        }
    }

    public int getPendingRequests() {
        return pending.size();
    }

    public void receiveManifest(@NonNull NbtCompound data) {
        val value = ResourceManifest.fromNbt(data);
        val fingerprint = value.fingerprint();
        boolean changed = !fingerprint.equals(manifestFingerprint);
        if (changed || !lastError.isEmpty()) {
            generation++;
            applied = false;
            lastError = "";
        }
        missing.clear();
        manifestFingerprint = fingerprint;
        manifest.clear();
        manifest.putAll(value.resourceMap());
        packageHashes.clear();
        value.packages().forEach(resourcePackage -> packageHashes.put(resourcePackage.id(), resourcePackage.hash()));
        pending.entrySet().removeIf(entry -> {
            val resource = manifest.get(entry.getKey());
            return resource == null || !entry.getValue().equals(resource.hash());
        });
        chunks.entrySet().removeIf(entry -> !entry.getValue().hash.equals(pending.get(entry.getKey())));
        for (val resource : value.resources()) {
            if (matchesLocal(resource)) pending.remove(resource.path());
            else {
                missing.add(resource.path());
                if (!pending.containsKey(resource.path())) request(resource);
            }
        }
        manifestsReceived++;
        addHistory("manifest:" + value.resources().size() + ":packages=" + value.packages().size()
            + ":missing=" + pending.size() + ":changed=" + changed);
        if (!missing.isEmpty()) {
            generation++;
            applied = false;
        } else if (!applied) reloadPack();
    }

    public void receiveData(@NonNull NbtCompound data) {
        val path = normalize(data.getString("path", ""));
        val hash = data.getString("hash", "");
        if (!data.getBoolean("active", false) && !hash.equals(pending.get(path))) return;
        val index = data.getInt("chunk", -1);
        val count = data.getInt("chunks", -1);
        val content = data.getByteArray("content");
        if (path.isEmpty() || hash.isEmpty() || index < 0 || count < 1 || index >= count
            || content.length > 256 * 1024) {
            reject(path, hash, "chunk-invalid");
            return;
        }
        ChunkSet set = chunks.compute(path, (ignored, old) -> old == null || !old.hash.equals(hash) || old.count != count
            ? new ChunkSet(hash, count) : old);
        synchronized (set) {
            set.parts.putIfAbsent(index, content);
            if (set.parts.size() != count) return;
            val size = set.parts.values().stream().mapToInt(bytes -> bytes.length).sum();
            if (size > MAX_FILE_BYTES) {
                reject(path, hash, "resource-too-large");
                return;
            }
            val bytes = new byte[size];
            int offset = 0;
            for (int part = 0; part < count; part++) {
                val value = set.parts.get(part);
                if (value == null) return;
                System.arraycopy(value, 0, bytes, offset, value.length);
                offset += value.length;
            }
            if (!hash.equals(ResourceHash.sha256(bytes))) {
                reject(path, hash, "hash-mismatch:" + path);
                return;
            }
            try {
                val target = targetPath(path);
                Files.createDirectories(target.getParent());
                val temporary = target.resolveSibling(target.getFileName() + ".part");
                Files.write(temporary, bytes);
                try {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
                chunks.remove(path, set);
                developmentAssets.remove(path);
                pending.remove(path, hash);
                val descriptor = manifest.get(path);
                if (descriptor != null && hash.equals(descriptor.hash())) missing.remove(path);
                filesStored++;
                addHistory("stored:" + path + ":bytes=" + bytes.length);
                if (pending.isEmpty() && missing.isEmpty()) {
                    lastError = "";
                    reloadPack();
                }
            } catch (IOException error) {
                reject(path, hash, "store:" + path + ":" + error.getClass().getSimpleName());
            }
        }
    }

    /** Records an automatic-download refusal and releases that request from the pending set. */
    public void receiveLimit(@NonNull NbtCompound data) {
        val path = normalize(data.getString("path", ""));
        val retryAfter = Math.max(0L, data.getLong("retry-after-ms", 0L));
        if (!pending.remove(path, data.getString("hash", ""))) return;
        chunks.remove(path);
        String detail = "auto-limited:" + (path.isEmpty() ? "resource" : path)
            + ":retry-after-ms=" + retryAfter;
        fail(detail);
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.sendSystemMessage(Component.literal(
                "NeigeEngine resource download was limited; complete the resource manually."
            ));
        }
    }

    public void refresh() {
        importDevelopmentResources();
        NeigeEngineMod.queueResourceAction(new GuiActionPayload("resource-refresh", "resources", NbtCodec.encode(new NbtCompound())));
        addHistory("refresh-request");
    }

    public boolean has(@NonNull String path) {
        ResourceDescriptor resource = manifest.get(normalize(path));
        return resource != null && matchesLocal(resource);
    }

    public @NonNull Path file(@NonNull String path) {
        return targetPath(path);
    }

    public @NonNull String stateJson() {
        return "{\"manifest\":" + manifest.size() + ",\"pending\":" + pending.size()
            + ",\"applied\":" + applied
            + ",\"manifests-received\":" + manifestsReceived + ",\"requests-sent\":" + requestsSent
            + ",\"files-stored\":" + filesStored
            + ",\"packages\":" + packageHashes.size() + ",\"pack-registered\":" + packRegistered
            + ",\"pack-loaded\":" + packLoaded() + ",\"session-selection\":" + sessionSelection
            + ",\"reload-in-progress\":" + reloadInProgress + ",\"pack-revision\":" + packRevision
            + ",\"root\":\"neige-engine/resources\",\"dev-root\":\"neige-engine/dev-resources\",\"last-error\":\""
            + escape(lastError) + "\",\"history\":" + historyJson() + "}";
    }

    private static boolean packLoaded() {
        return Minecraft.getInstance().getResourceManager().listPacks().anyMatch(pack -> PACK_ID.equals(pack.packId()));
    }

    private void request(@NonNull ResourceDescriptor resource) {
        pending.put(resource.path(), resource.hash());
        requestsSent++;
        NeigeEngineMod.queueResourceAction(new GuiActionPayload("resource-request", "resources",
            NbtCodec.encode(new NbtCompound().putString("path", resource.path()).putString("hash", resource.hash()))));
    }

    private boolean matchesLocal(@NonNull ResourceDescriptor resource) {
        try {
            val target = targetPath(resource.path());
            if (!Files.isRegularFile(target) || Files.size(target) != resource.size()) return false;
            return resource.hash().equals(ResourceHash.sha256(Files.readAllBytes(target)));
        } catch (IOException error) {
            return false;
        }
    }

    private void reloadPack() {
        val requested = generation;
        synchronized (this) {
            if (reloadInProgress) {
                reloadQueued = true;
                return;
            }
            reloadInProgress = true;
        }
        try {
            ensurePackMetadata(resourceRoot());
            val minecraft = Minecraft.getInstance();
            selectPack(minecraft);
            minecraft.reloadResourcePacks().whenComplete((ignored, error) -> minecraft.execute(() -> {
                if (requested == generation) {
                    if (error != null) fail("pack-reload:" + error.getClass().getSimpleName());
                    else if (sessionSelection && !packLoaded()) fail("pack-inactive");
                    else {
                        applied = missing.isEmpty() && lastError.isEmpty();
                        packRevision++;
                        addHistory("pack-reloaded");
                    }
                }
                boolean repeat;
                synchronized (this) {
                    reloadInProgress = false;
                    repeat = reloadQueued;
                    reloadQueued = false;
                }
                if (repeat) reloadPack();
            }));
        } catch (IOException | RuntimeException error) {
            fail("pack-metadata:" + error.getClass().getSimpleName());
            synchronized (this) {
                reloadInProgress = false;
                reloadQueued = false;
            }
        }
    }

    private @NonNull Path resourceRoot() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("neige-engine").resolve("resources");
    }

    private @NonNull Path developmentRoot() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("neige-engine").resolve("dev-resources");
    }

    private @NonNull Path targetPath(@NonNull String path) {
        String value = normalize(path);
        if (value.isEmpty() || value.contains("..") || value.startsWith("/")) throw new IllegalArgumentException("Invalid resource path");
        if (value.startsWith("assets/neigeengine/")) return resourceRoot().resolve(value).normalize();
        return resourceRoot().resolve("files").resolve(value).normalize();
    }

    private static void ensurePackMetadata(@NonNull Path root) throws IOException {
        Files.createDirectories(root.resolve("assets").resolve("neigeengine"));
        Path metadata = root.resolve("pack.mcmeta");
        if (!Files.isRegularFile(metadata)) {
            Files.writeString(metadata, "{\"pack\":{\"description\":\"NeigeEngine resources\",\"min_format\":[97,1],\"max_format\":97}}", StandardCharsets.UTF_8);
        }
    }

    /**
     * Imports files dropped into the persistent development directory as
     * {@code neigeengine:<relative-path>} resources. Existing downloaded
     * resources are retained; a development file with the same path is the
     * deliberate local override.
     */
    private void importDevelopmentResources() {
        val sourceRoot = developmentRoot();
        try {
            Files.createDirectories(sourceRoot);
            developmentAssets.clear();
            try (var files = Files.walk(sourceRoot)) {
                for (val source : files.filter(Files::isRegularFile).toList()) {
                    val relative = sourceRoot.relativize(source).toString().replace('\\', '/');
                    if (relative.isBlank() || relative.contains("..")) continue;
                    val assetRoot = resourceRoot().resolve("assets").resolve("neigeengine").normalize();
                    val target = assetRoot.resolve(relative).normalize();
                    if (!target.startsWith(assetRoot)) continue;
                    Files.createDirectories(target.getParent());
                    val temporary = target.resolveSibling(target.getFileName() + ".part");
                    Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
                    try {
                        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ignored) {
                        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    developmentAssets.add("assets/neigeengine/" + relative);
                }
            }
            if (!developmentAssets.isEmpty()) addHistory("dev-import:" + developmentAssets.size());
            reloadPack();
        } catch (IOException | RuntimeException error) {
            fail("dev-import:" + error.getClass().getSimpleName());
        }
    }

    private @NonNull String normalize(@Nullable String value) {
        var result = value == null ? "" : value.replace('\\', '/').trim();
        while (result.startsWith("/")) result = result.substring(1);
        return result;
    }

    private synchronized void addHistory(@NonNull String value) {
        if (history.size() >= 32) history.remove(0);
        history.add(value);
    }

    private void reject(@NonNull String path, @NonNull String hash, @NonNull String reason) {
        pending.remove(path, hash);
        chunks.remove(path);
        fail(reason);
    }

    private void fail(@NonNull String value) {
        applied = false;
        lastError = value;
        addHistory("error:" + value);
    }

    private synchronized @NonNull String historyJson() {
        return "[" + history.stream().map(value -> "\"" + escape(value) + "\"").collect(java.util.stream.Collectors.joining(",")) + "]";
    }

    private static @NonNull String escape(@Nullable String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Keep withdrawn cache entries out of both direct lookups and scans such as the font loader. */
    static final class SessionPack extends PathPackResources {
        private final @NonNull Set<String> visible;

        SessionPack(@NonNull PackLocationInfo info, @NonNull Path root, @NonNull Set<String> visible) {
            super(info, root);
            this.visible = visible;
        }

        private boolean includes(@NonNull Identifier id) {
            return "neigeengine".equals(id.getNamespace()) && visible.contains("assets/neigeengine/" + id.getPath());
        }

        @Override
        public @Nullable IoSupplier<InputStream> getResource(@NonNull PackType type, @NonNull Identifier id) {
            return includes(id) ? super.getResource(type, id) : null;
        }

        @Override
        public void listResources(@NonNull PackType type, @NonNull String namespace, @NonNull String path,
                                  @NonNull PackResources.ResourceOutput output) {
            super.listResources(type, namespace, path, (id, supplier) -> {
                if (includes(id)) output.accept(id, supplier);
            });
        }
    }

    private static final class ChunkSet {
        private final @NonNull String hash;
        private final int count;
        private final @NonNull Map<Integer, byte[]> parts = new LinkedHashMap<>();

        private ChunkSet(@NonNull String hash, int count) {
            this.hash = hash;
            this.count = count;
        }
    }
}
