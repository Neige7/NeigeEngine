package pers.neige.engine.client.resource;

import java.nio.file.Path;
import java.util.Set;
import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.jetbrains.annotations.Nullable;
import static pers.neige.engine.client.resource.ClientResourceManager.PACK_ID;

final class PackFactory {
    // Keep the same location and source identity across reloads and selection screen visits.
    private static final @NonNull PackLocationInfo INFO = new PackLocationInfo(PACK_ID,
        Component.literal("NeigeEngine resources"), PackSource.create(value -> value, true), java.util.Optional.empty());

    private PackFactory() {}

    static @Nullable Pack local(@NonNull LocalPackFiles files) {
        var info = new PackLocationInfo(LocalPackResources.ID, Component.literal("NeigeEngine local base"),
            PackSource.BUILT_IN, java.util.Optional.empty());
        var supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openMetadata(PackLocationInfo location) {
                return new LocalPackResources(location, files);
            }

            @Override
            public java.util.stream.Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
                return java.util.stream.Stream.of(new LocalPackResources(location, files));
            }
        };
        var pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES,
            new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
        return pack == null ? null : pack.hidden();
    }

    static @Nullable Pack create(@NonNull Path root, boolean sessionSelection, @NonNull Supplier<Set<String>> visible) {
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public @NonNull PackResources openMetadata(@NonNull PackLocationInfo location) {
                return new PathPackResources(location, root);
            }

            @Override
            public @NonNull java.util.stream.Stream<PackResources> openResources(@NonNull PackLocationInfo location,
                                                                               @NonNull Pack.Metadata metadata) {
                val files = visible.get();
                return java.util.stream.Stream.of(files == null ? new PathPackResources(location, root)
                    : new ClientResourceManager.SessionPack(location, root, files));
            }
        };
        return Pack.readMetaAndCreate(INFO, supplier, PackType.CLIENT_RESOURCES,
            new PackSelectionConfig(false, Pack.Position.TOP, sessionSelection));
    }
}
