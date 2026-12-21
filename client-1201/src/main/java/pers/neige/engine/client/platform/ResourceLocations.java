package pers.neige.engine.client.platform;

import lombok.NonNull;
import net.minecraft.resources.ResourceLocation;

/** Forge 47.x compatible ResourceLocation factories avoiding methods backported only in Forge 47.3.6+. */
@SuppressWarnings("removal")
public final class ResourceLocations {
    private ResourceLocations() {}

    public static @NonNull ResourceLocation fromNamespaceAndPath(@NonNull String namespace, @NonNull String path) {
        return new ResourceLocation(namespace, path);
    }

    public static @NonNull ResourceLocation parse(@NonNull String location) {
        return new ResourceLocation(location);
    }

    public static @NonNull ResourceLocation withDefaultNamespace(@NonNull String path) {
        return new ResourceLocation(ResourceLocation.DEFAULT_NAMESPACE, path);
    }
}
