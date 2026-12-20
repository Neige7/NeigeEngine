package pers.neige.engine.common.resource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.NbtTag;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Compact resource manifest shared by the server plugin and client mod. */
public record ResourceManifest(List<ResourceDescriptor> resources, List<ResourcePackage> packages) {
    public static final int VERSION = 1;

    public ResourceManifest(@Nullable List<ResourceDescriptor> resources,
                            @Nullable List<ResourcePackage> packages) {
        this.resources = sortedResources(resources);
        this.packages = sortedPackages(packages);
    }

    @Override
    @NonNull
    public List<ResourceDescriptor> resources() {
        return resources;
    }

    @Override
    @NonNull
    public List<ResourcePackage> packages() {
        return packages;
    }

    @NonNull
    public NbtCompound toNbt() {
        val resourceList = new NbtList();
        for (ResourceDescriptor resource : resources) resourceList.addTag(NbtTag.compound(resource.toNbt()));
        val packageList = new NbtList();
        for (ResourcePackage resourcePackage : packages) packageList.addTag(NbtTag.compound(resourcePackage.toNbt()));
        return new NbtCompound().putInt("version", VERSION).putList("resources", resourceList)
            .putList("packages", packageList);
    }

    @NonNull
    public static ResourceManifest fromNbt(@Nullable NbtCompound tag) {
        val resources = new ArrayList<ResourceDescriptor>();
        val resourceList = tag == null ? null : tag.getList("resources");
        if (resourceList != null) {
            for (NbtTag value : resourceList.values()) {
                if (value.type() == NbtTag.Type.COMPOUND) resources.add(ResourceDescriptor.fromNbt((NbtCompound) value.value()));
            }
        }
        val packages = new ArrayList<ResourcePackage>();
        val packageList = tag == null ? null : tag.getList("packages");
        if (packageList != null) {
            for (NbtTag value : packageList.values()) {
                if (value.type() == NbtTag.Type.COMPOUND) packages.add(ResourcePackage.fromNbt((NbtCompound) value.value()));
            }
        }
        return new ResourceManifest(resources, packages);
    }

    @NonNull
    public Map<String, ResourceDescriptor> resourceMap() {
        val result = new LinkedHashMap<String, ResourceDescriptor>();
        for (ResourceDescriptor resource : resources) result.put(resource.path(), resource);
        return result;
    }

    @NonNull
    public Map<String, ResourcePackage> packageMap() {
        val result = new LinkedHashMap<String, ResourcePackage>();
        for (ResourcePackage resourcePackage : packages) result.put(resourcePackage.id(), resourcePackage);
        return result;
    }

    /** Returns a stable identity for the files and packages advertised by this manifest. */
    @NonNull
    public String fingerprint() {
        val value = new StringBuilder();
        for (ResourceDescriptor resource : resources) {
            value.append("resource\n").append(resource.path()).append('\n')
                .append(resource.hash()).append('\n').append(resource.size()).append('\n')
                .append(resource.packageId()).append('\n').append(resource.packageRoot()).append('\n');
        }
        for (ResourcePackage resourcePackage : packages) {
            value.append("package\n").append(resourcePackage.id()).append('\n')
                .append(resourcePackage.root()).append('\n').append(resourcePackage.hash()).append('\n')
                .append(resourcePackage.size()).append('\n').append(resourcePackage.files()).append('\n');
        }
        return ResourceHash.sha256(value.toString().getBytes(StandardCharsets.UTF_8));
    }

    @NonNull
    private static List<ResourceDescriptor> sortedResources(@Nullable List<ResourceDescriptor> values) {
        val result = values == null ? new ArrayList<ResourceDescriptor>() : new ArrayList<>(values);
        result.removeIf(value -> value == null || value.path().isEmpty());
        result.sort(Comparator.comparing(ResourceDescriptor::path));
        return List.copyOf(result);
    }

    @NonNull
    private static List<ResourcePackage> sortedPackages(@Nullable List<ResourcePackage> values) {
        val result = values == null ? new ArrayList<ResourcePackage>() : new ArrayList<>(values);
        result.removeIf(value -> value == null || value.id().isEmpty());
        result.sort(Comparator.comparing(ResourcePackage::id));
        return List.copyOf(result);
    }
}
