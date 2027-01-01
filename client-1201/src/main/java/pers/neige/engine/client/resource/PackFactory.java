package pers.neige.engine.client.resource;

import java.nio.file.Path;
import java.util.Set;
import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.jetbrains.annotations.Nullable;
import static pers.neige.engine.client.resource.ClientResourceManager.PACK_ID;

final class PackFactory {
    private PackFactory() {}

    static @Nullable Pack local(@NonNull LocalPackFiles files) {
        Pack.ResourcesSupplier supplier = id -> new LocalPackResources(id, files);
        val info = Pack.readPackInfo(LocalPackResources.ID, supplier);
        return info == null ? null : Pack.create(LocalPackResources.ID, Component.literal("NeigeEngine local base"),
            true, supplier, info, PackType.CLIENT_RESOURCES, Pack.Position.BOTTOM, true, PackSource.BUILT_IN);
    }

    static @Nullable Pack create(@NonNull Path root, boolean sessionSelection, @NonNull Supplier<Set<String>> visible) {
        Pack.ResourcesSupplier supplier = id -> {
            val files = visible.get();
            return files == null ? new PathPackResources(id, root, false)
                : new ClientResourceManager.SessionPack(id, root, files);
        };
        val info = Pack.readPackInfo(PACK_ID, supplier);
        return info == null ? null : Pack.create(PACK_ID, Component.literal("NeigeEngine resources"), false,
            supplier, info, PackType.CLIENT_RESOURCES, Pack.Position.TOP, sessionSelection, PackSource.DEFAULT);
    }
}
