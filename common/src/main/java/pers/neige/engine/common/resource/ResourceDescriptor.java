package pers.neige.engine.common.resource;

import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** One persistent resource file advertised by a NeigeEngine server. */
public record ResourceDescriptor(String path, String hash, long size, String packageId, String packageRoot) {
    public ResourceDescriptor(@Nullable String path, @Nullable String hash, long size,
                              @Nullable String packageId, @Nullable String packageRoot) {
        this.path = normalize(path);
        this.hash = hash == null ? "" : hash;
        this.size = Math.max(0L, size);
        this.packageId = packageId == null ? "" : packageId;
        this.packageRoot = normalizeRoot(packageRoot);
    }

    @Override
    @NonNull
    public String path() {
        return path;
    }

    @Override
    @NonNull
    public String hash() {
        return hash;
    }

    @Override
    @NonNull
    public String packageId() {
        return packageId;
    }

    @Override
    @NonNull
    public String packageRoot() {
        return packageRoot;
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound().putString("path", path).putString("hash", hash);
        if (size != 0L) tag.putLong("size", size);
        if (!packageId.isEmpty()) tag.putString("package", packageId);
        if (!packageRoot.isEmpty()) tag.putString("package-root", packageRoot);
        return tag;
    }

    @NonNull
    public static ResourceDescriptor fromNbt(@NonNull NbtCompound tag) {
        return new ResourceDescriptor(tag.getString("path", ""), tag.getString("hash", ""),
            tag.getLong("size", 0L), tag.getString("package", ""), tag.getString("package-root", ""));
    }

    @NonNull
    private static String normalize(@Nullable String value) {
        String result = value == null ? "" : value.replace('\\', '/').trim();
        while (result.startsWith("/")) result = result.substring(1);
        return result;
    }

    @NonNull
    private static String normalizeRoot(@Nullable String value) {
        val result = normalize(value);
        return ".".equals(result) ? "" : result;
    }
}
