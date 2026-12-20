package pers.neige.engine.common.resource;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Stable SHA-256 helpers for file and package cache keys. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResourceHash {

    @NonNull
    public static String sha256(@NonNull byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    @NonNull
    public static String packageHash(@Nullable List<ResourceDescriptor> resources) {
        StringBuilder value = new StringBuilder();
        if (resources != null) {
            resources.stream().filter(resource -> resource != null)
                .sorted(java.util.Comparator.comparing(ResourceDescriptor::path))
                .forEach(resource -> value.append(resource.path()).append('\n')
                    .append(resource.hash()).append('\n').append(resource.size()).append('\n'));
        }
        return sha256(value.toString().getBytes(StandardCharsets.UTF_8));
    }
}
