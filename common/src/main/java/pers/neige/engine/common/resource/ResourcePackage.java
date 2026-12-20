package pers.neige.engine.common.resource;

import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Package-level hash advertised alongside individual file hashes. */
public record ResourcePackage(String id, String root, String hash, long size, int files) {
    public ResourcePackage(@Nullable String id, @Nullable String root, @Nullable String hash,
                           long size, int files) {
        this.id = id == null ? "" : id;
        this.root = root == null ? "" : root;
        this.hash = hash == null ? "" : hash;
        this.size = Math.max(0L, size);
        this.files = Math.max(0, files);
    }

    @Override
    @NonNull
    public String id() {
        return id;
    }

    @Override
    @NonNull
    public String root() {
        return root;
    }

    @Override
    @NonNull
    public String hash() {
        return hash;
    }

    @NonNull
    public NbtCompound toNbt() {
        return new NbtCompound().putString("id", id).putString("root", root)
            .putString("hash", hash).putLong("size", size).putInt("files", files);
    }

    @NonNull
    public static ResourcePackage fromNbt(@NonNull NbtCompound tag) {
        return new ResourcePackage(tag.getString("id", ""), tag.getString("root", ""),
            tag.getString("hash", ""), tag.getLong("size", 0L), tag.getInt("files", 0));
    }
}
