package pers.neige.engine.client.resource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;

/** Only expose indexed assets, including for pack-wide scans (fonts, models and animations). */
final class LocalPackResources extends PathPackResources {
    static final String ID = "neigeengine-local-base";
    private final LocalPackFiles files;

    LocalPackResources(PackLocationInfo info, LocalPackFiles files) {
        this(info, files.root(), files);
    }

    private LocalPackResources(PackLocationInfo info, Path root, LocalPackFiles files) {
        super(info, root);
        this.files = files;
    }

    // Forge reads this from the metadata supplier before creating its Pack.Info.
    @Override
    public boolean isHidden() {
        return true;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... parts) {
        if (parts.length != 1 || !"pack.mcmeta".equals(parts[0])) return null;
        if (Files.notExists(files.root().resolve("pack.mcmeta"), LinkOption.NOFOLLOW_LINKS)) {
            return () -> new ByteArrayInputStream(ClientResourceManager.PACK_METADATA.getBytes(StandardCharsets.UTF_8));
        }
        return () -> files.open("pack.mcmeta");
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? files.assets().keySet() : Set.of();
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        if (type != PackType.CLIENT_RESOURCES ||
            !files.assets().getOrDefault(id.getNamespace(), Set.of()).contains(id.getPath())) return null;
        return () -> files.open("assets/" + id.getNamespace() + "/" + id.getPath());
    }

    @Override
    public void listResources(PackType type, String namespace, String path, PackResources.ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES) return;
        String prefix = path.isEmpty() ? "" : path + "/";
        for (String name : files.assets().getOrDefault(namespace, Set.of())) {
            if (name.startsWith(prefix)) {
                var id = Identifier.fromNamespaceAndPath(namespace, name);
                output.accept(id, () -> files.open("assets/" + namespace + "/" + name));
            }
        }
    }
}
