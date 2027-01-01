package pers.neige.engine.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.resource.ResourceDescriptor;

/** Keep the temporary cache overlay separate from both user packs and the local base. */
final class ResourceOverlay {
    static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;

    private boolean temporary;
    private boolean removed;
    private Set<String> baseHits = Set.of();

    // The same manifest can move between providers after a file edit or cache eviction.
    boolean replaceBaseHits(Set<String> paths) {
        if (baseHits.equals(paths)) return false;
        baseHits = Set.copyOf(paths);
        return true;
    }

    boolean fromBase(String path) {
        return baseHits.contains(path);
    }

    boolean temporary() {
        return temporary;
    }

    boolean removed() {
        return removed;
    }

    void uncheck() {
        temporary = false;
        removed = true;
    }

    void disconnect() {
        temporary = false;
        removed = false;
        baseHits = Set.of();
    }

    boolean developmentCovers(boolean enabled, boolean saved, boolean imported) {
        return imported && (saved || (enabled && !removed));
    }

    void select(boolean enabled, boolean selected, BooleanSupplier add) {
        if (temporary && !selected) uncheck();
        if (enabled && !selected && !removed) temporary = add.getAsBoolean();
    }

    boolean release(boolean saved, BooleanSupplier remove, BooleanSupplier loaded) {
        if (!temporary) return false;
        temporary = false;
        if (saved) return false;
        if (remove.getAsBoolean()) return true;
        removed = true;
        return loaded.getAsBoolean();
    }

    static boolean matches(Path file, ResourceDescriptor descriptor) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) != descriptor.size()) return false;
            try (var input = Files.newInputStream(file)) {
                return matches(input, descriptor);
            }
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    static boolean matches(InputStream input, ResourceDescriptor descriptor) throws IOException {
        if (descriptor.size() > MAX_FILE_BYTES || descriptor.hash().length() != 64) return false;
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            int remaining = (int) descriptor.size();
            byte[] buffer = new byte[Math.min(8192, remaining)];
            while (remaining > 0) {
                int read = input.read(buffer, 0, Math.min(remaining, buffer.length));
                if (read <= 0) return false;
                digest.update(buffer, 0, read);
                remaining -= read;
            }
            return input.read() == -1 && descriptor.hash().equals(HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    // Minecraft returns the filtered stack in increasing priority. Only a temporary selection can
    // disappear on the next manifest. Never look through a user-selected pack, even our own cache.
    static <T> @Nullable T top(List<T> stack, Predicate<T> temporary) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            T resource = stack.get(i);
            if (!temporary.test(resource)) return resource;
        }
        return null;
    }

    static Set<String> snapshot(Map<String, ResourceDescriptor> manifest, Set<String> missing,
                                Set<String> development, Predicate<ResourceDescriptor> cached) {
        var visible = new HashSet<String>();
        for (var descriptor : manifest.values()) {
            String path = descriptor.path();
            if (!missing.contains(path) && cached.test(descriptor)) visible.add(path);
        }
        // Explicit imports remain visible while a request is pending. A successful download
        // clears the import marker for that path before the next snapshot.
        visible.addAll(development);
        return Set.copyOf(visible);
    }
}
