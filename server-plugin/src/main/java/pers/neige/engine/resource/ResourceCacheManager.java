package pers.neige.engine.resource;

import com.germmc.mysqlsafermodified.utils.FoliaScheduler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.bukkit.entity.Player;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.resource.ResourceDescriptor;
import pers.neige.engine.common.resource.ResourceHash;
import pers.neige.engine.common.resource.ResourceManifest;
import pers.neige.engine.common.resource.ResourcePackage;

/** Server-side persistent resource catalog, cache protocol, and automatic request limiter. */
@Getter
public final class ResourceCacheManager {
    private static final int CHUNK_BYTES = 256 * 1024;
    private static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;
    private static final @NonNull String PACKAGE_MARKER = ".neigeengine-package";
    private static final @NonNull String LEGACY_PACKAGE_MARKER = "neigeengine.package";
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull Path root;
    private final @NonNull Map<UUID, RateWindow> windows = new ConcurrentHashMap<>();
    @NonNull
    private volatile ResourceManifest manifest = new ResourceManifest(List.of(), List.of());
    private volatile @NonNull String fingerprint = manifest.fingerprint();

    public ResourceCacheManager(@NonNull NeigeEnginePlugin plugin) {
        this.plugin = plugin;
        root = plugin.getDataFolder().toPath().resolve("resources");
    }

    public synchronized void reload() {
        try {
            Files.createDirectories(root);
            manifest = scan();
            plugin.recordEvent("resource-manifest:" + manifest.resources().size() + ":packages=" + manifest.packages().size());
        } catch (IOException error) {
            manifest = new ResourceManifest(List.of(), List.of());
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Unable to scan NeigeEngine resources", error);
        }
        fingerprint = manifest.fingerprint();
    }

    @NonNull
    public ResourceManifest manifest() {
        return manifest;
    }

    public void sendManifest(@NonNull Player player) {
        if (FoliaScheduler.isAsyncContext()) {
            FoliaScheduler.runEntity(plugin, player, () -> publish(player), () -> {});
            return;
        }
        publish(player);
    }

    private void publish(@NonNull Player player) {
        plugin.getEffects().manifestChanged(player);
        if (!plugin.getConfig().getBoolean("resources.auto-sync", true)) return;
        plugin.sendPayload(player, "resource-manifest", "resources", manifest.toNbt());
        plugin.recordEvent("resource-manifest-send:" + player.getName() + ":" + manifest.resources().size());
    }

    public void handleRequest(@NonNull Player player, @NonNull NbtCompound request) {
        handleRequest(player, request, false);
    }

    /** Active API pushes bypass the automatic request rate limit by design. */
    public void handleRequest(@NonNull Player player, @NonNull NbtCompound request, boolean active) {
        if (!active && !plugin.getConfig().getBoolean("resources.auto-sync", true)) return;
        val path = request.getString("path", "");
        val descriptor = manifest.resourceMap().get(path);
        if (descriptor == null || !active && !descriptor.hash().equals(request.getString("hash", ""))) {
            plugin.recordEvent("resource-request-stale:" + player.getName());
            sendManifest(player);
            return;
        }
        if (!active && !allowAutomatic(player, descriptor.size())) {
            plugin.sendPayload(player, "resource-limit", "resources",
                new NbtCompound().putString("path", descriptor.path()).putString("hash", descriptor.hash())
                    .putLong("retry-after-ms", retryAfterMillis(player)));
            plugin.recordEvent("resource-auto-limited:" + player.getName());
            return;
        }
        try {
            val file = safePath(descriptor.path());
            val bytes = Files.readAllBytes(file);
            if (bytes.length > MAX_FILE_BYTES || !ResourceHash.sha256(bytes).equals(descriptor.hash())) {
                plugin.recordEvent("resource-skip-changed:" + descriptor.path());
                reload();
                sendManifest(player);
                return;
            }
            val chunks = Math.max(1, (bytes.length + CHUNK_BYTES - 1) / CHUNK_BYTES);
            for (var index = 0; index < chunks; index++) {
                val start = index * CHUNK_BYTES;
                val length = Math.min(CHUNK_BYTES, bytes.length - start);
                val chunk = java.util.Arrays.copyOfRange(bytes, start, start + length);
                val data = new NbtCompound().putString("path", descriptor.path())
                    .putBoolean("active", active)
                    .putString("hash", descriptor.hash()).putInt("chunk", index).putInt("chunks", chunks)
                    .putByteArray("content", chunk);
                plugin.sendPayload(player, "resource-data", descriptor.path(), data);
            }
            plugin.recordEvent("resource-send:" + player.getName() + ":" + descriptor.path()
                + ":chunks=" + chunks + (active ? ":active" : ":automatic"));
        } catch (IOException error) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Unable to send NeigeEngine resource " + descriptor.path(), error);
        }
    }

    public void push(@NonNull Player player, @NonNull String path) {
        val descriptor = manifest.resourceMap().get(path);
        if (descriptor == null) throw new IllegalArgumentException("Unknown resource: " + path);
        handleRequest(player, new NbtCompound().putString("path", path), true);
    }

    @NonNull
    public String stateJson() {
        return "{\"auto-sync\":" + plugin.getConfig().getBoolean("resources.auto-sync", true)
            + ",\"resources\":" + manifest.resources().size() + ",\"packages\":"
            + manifest.packages().size() + ",\"root\":\"resources\"}";
    }

    private boolean allowAutomatic(@NonNull Player player, long bytes) {
        val now = System.currentTimeMillis();
        val windowMillis = Math.max(1L, plugin.getConfig().getLong("resources.auto-window-ms", 60_000L));
        val maxBytes = Math.max(1L, plugin.getConfig().getLong("resources.auto-max-bytes", 8L * 1024L * 1024L));
        val window = windows.compute(player.getUniqueId(), (ignored, old) -> {
            if (old == null || now - old.startedAt >= windowMillis) return new RateWindow(now, 0L, 0);
            return old;
        });
        synchronized (window) {
            if (window.requests >= 64 || bytes > maxBytes - window.bytes) return false;
            window.requests++;
            window.bytes += Math.max(0L, bytes);
            return true;
        }
    }

    private long retryAfterMillis(@NonNull Player player) {
        val window = windows.get(player.getUniqueId());
        if (window == null) return 0L;
        return Math.max(0L, plugin.getConfig().getLong("resources.auto-window-ms", 60_000L)
            - (System.currentTimeMillis() - window.startedAt));
    }

    @NonNull
    private ResourceManifest scan() throws IOException {
        val resources = new ArrayList<ResourceDescriptor>();
        try (val files = Files.walk(root)) {
            files.filter(Files::isRegularFile).forEach(file -> {
                val fileName = file.getFileName().toString();
                if (isMarker(fileName)) return;
                try {
                    val size = Files.size(file);
                    if (size > MAX_FILE_BYTES) {
                        plugin.getLogger().warning("Ignoring oversized NeigeEngine resource: " + root.relativize(file));
                        return;
                    }
                    val bytes = Files.readAllBytes(file);
                    val packageLocation = packageLocation(file);
                    resources.add(new ResourceDescriptor(root.relativize(file).toString(),
                        ResourceHash.sha256(bytes), size, packageLocation.id(), packageLocation.root()));
                } catch (IOException error) {
                    plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Unable to hash NeigeEngine resource " + root.relativize(file), error);
                }
            });
        }
        val grouped = new LinkedHashMap<String, List<ResourceDescriptor>>();
        for (ResourceDescriptor resource : resources) {
            if (!resource.packageId().isEmpty()) grouped.computeIfAbsent(resource.packageId(), ignored -> new ArrayList<>()).add(resource);
        }
        val packages = new ArrayList<ResourcePackage>();
        for (val entry : grouped.entrySet()) {
            val values = entry.getValue();
            val size = values.stream().mapToLong(ResourceDescriptor::size).sum();
            val root = values.stream().map(ResourceDescriptor::packageRoot).filter(value -> !value.isEmpty()).findFirst().orElse("");
            packages.add(new ResourcePackage(entry.getKey(), root, ResourceHash.packageHash(values), size, values.size()));
        }
        resources.sort(Comparator.comparing(ResourceDescriptor::path));
        return new ResourceManifest(resources, packages);
    }

    @NonNull
    private PackageLocation packageLocation(@NonNull Path file) {
        var current = file.getParent();
        while (current != null && current.startsWith(root)) {
            val marker = Files.isRegularFile(current.resolve(PACKAGE_MARKER))
                ? current.resolve(PACKAGE_MARKER) : current.resolve(LEGACY_PACKAGE_MARKER);
            if (Files.isRegularFile(marker)) {
                try {
                    var id = Files.readAllLines(marker, StandardCharsets.UTF_8).stream()
                        .map(String::trim).filter(value -> !value.isEmpty()).findFirst().orElse("");
                    if (id.isEmpty()) id = current.getFileName().toString();
                    return new PackageLocation(id, root.relativize(current).toString());
                } catch (IOException ignored) {
                    return new PackageLocation(current.getFileName().toString(), root.relativize(current).toString());
                }
            }
            if (current.equals(root)) break;
            current = current.getParent();
        }
        return new PackageLocation("", "");
    }

    @NonNull
    private Path safePath(@NonNull String value) throws IOException {
        if (value == null || value.isBlank() || value.contains("..")) throw new IOException("Invalid resource path");
        val result = root.resolve(value.replace('\\', '/')).normalize();
        if (!result.startsWith(root)) throw new IOException("Invalid resource path");
        return result;
    }

    private static boolean isMarker(@NonNull String value) {
        return PACKAGE_MARKER.equals(value) || LEGACY_PACKAGE_MARKER.equals(value);
    }

    private static final class RateWindow {
        private final long startedAt;
        private long bytes;
        private int requests;

        private RateWindow(long startedAt, long bytes, int requests) {
            this.startedAt = startedAt;
            this.bytes = bytes;
            this.requests = requests;
        }
    }

    private record PackageLocation(@NonNull String id, @NonNull String root) {
    }
}
