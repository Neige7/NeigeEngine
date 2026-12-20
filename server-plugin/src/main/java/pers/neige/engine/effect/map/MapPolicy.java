package pers.neige.engine.effect.map;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.PlayerAccess;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.MapImage;

/** Keep world and player filters server-side. Send only the selected map. */
public record MapPolicy(@NonNull String world, @Nullable PlayerAccess condition, @NonNull NbtCompound data,
                 @Nullable MapImageFile file, @NonNull AtomicReference<MapImage> image) {
    public boolean allows(@NonNull String currentWorld, @NonNull Predicate<PlayerAccess> access) {
        return (world.isBlank() || currentWorld.equals(world)) && (condition == null || access.test(condition));
    }

    public static @NonNull List<MapPolicy> load(@NonNull ConfigurationSection maps, @NonNull PlayerAccess.Compiler compiler) throws IOException {
        return load(maps, new HashMap<>(), compiler);
    }

    public static @NonNull List<MapPolicy> load(@NonNull Path root, @NonNull PlayerAccess.Compiler compiler) throws IOException {
        val sources = new HashMap<String, Path>();
        val maps = ConfigFolder.MAPS.loadDirectory(root.resolve("maps"), sources);
        sources.replaceAll((id, relative) -> root.resolve(relative));
        return load(maps, sources, compiler);
    }

    private static @NonNull List<MapPolicy> load(@NonNull ConfigurationSection maps,
                                                 @NonNull Map<String, Path> sources, @NonNull PlayerAccess.Compiler compiler) throws IOException {
        val result = new ArrayList<MapPolicy>();
        val files = new HashMap<Path, MapImageFile>();
        for (val id : maps.getKeys(false)) {
            val section = maps.getConfigurationSection(id);
            if (section == null || !section.getBoolean("enabled", false)) continue;
            val markers = new NbtCompound();
            val entries = section.getConfigurationSection("markers");
            if (entries != null) {
                if (entries.getKeys(false).size() > 16) throw new IOException("maps/ 中 " + id + " 最多支持 16 个标记");
                for (val name : entries.getKeys(false)) {
                    val node = entries.getConfigurationSection(name);
                    if (node == null) throw new IOException("maps/ 中 " + id + " 的标记格式不正确");
                    val label = node.getString("label", name);
                    if (label.isBlank() || label.length() > 32) throw new IOException("maps/ 中 " + id + " 的标记名应为 1 到 32 字符");
                    val marker = new NbtCompound().putString("label", label);
                    for (val axis : List.of("x", "y", "z")) {
                        double value = node.getDouble(axis, Double.NaN);
                        if (!Double.isFinite(value) || Math.abs(value) > 30_000_000) throw new IOException("maps/ 中 " + id + " 的 " + name + " 缺少有效 " + axis);
                        marker.putDouble(axis, value);
                    }
                    markers.putCompound(name, marker);
                }
            }
            val data = new NbtCompound().putString("id", id).putCompound("markers", markers)
                .putInt("radius", Math.max(8, Math.min(48, section.getInt("radius", 24))))
                .putInt("columns-per-tick", Math.max(16, Math.min(256, section.getInt("columns-per-tick", 96))))
                .putBoolean("disk-cache", section.getBoolean("disk-cache", false))
                .putInt("cache-version", Math.max(1, section.getInt("cache-version", 1)))
                .putInt("max-zoom", Integer.highestOneBit(Math.max(1, Math.min(8, section.getInt("max-zoom", 1)))))
                .putBoolean("edge-arrows", section.getBoolean("edge-arrows", false))
                .putBoolean("health-bars", section.getBoolean("health-bars", false))
                .putInt("health-width", Math.max(12, Math.min(96, section.getInt("health-width", 36))))
                .putInt("health-height", Math.max(3, Math.min(16, section.getInt("health-height", 4))))
                .putString("health-texture", section.getString("health-texture", ""))
                .putString("health-background", section.getString("health-background", ""))
                .putInt("health-range", Math.max(1, Math.min(48, section.getInt("health-range", 24))));
            MapImageFile file = null;
            MapImage image = null;
            if (section.contains("image")) {
                val node = section.getConfigurationSection("image");
                if (node == null) throw new IOException("maps/ 中 " + id + " 的 image 应为配置段");
                val texture = node.getString("texture", "");
                if (!texture.isBlank()) {
                    try {
                        if (node.contains("blocks-per-pixel") && !(node.get("blocks-per-pixel") instanceof Number)) {
                            throw new IllegalArgumentException();
                        }
                        image = new MapImage(texture, node.getDouble("blocks-per-pixel", 1),
                            node.getDouble("offset-x", Double.NaN), node.getDouble("offset-z", Double.NaN));
                    } catch (IllegalArgumentException invalid) {
                        throw new IOException("maps/ 中 " + id + " 的图片资源路径、比例或偏移无效");
                    }
                    val path = sources.get(id);
                    if (path != null) {
                        file = files.get(path);
                        if (file == null) {
                            file = new MapImageFile(path);
                            files.put(path, file);
                        }
                    }
                }
            }
            val access = PlayerAccess.load("mapId", id, section.get("condition"), section.get("permission"), compiler);
            result.add(new MapPolicy(section.getString("world", "").trim(), access,
                data, file, new AtomicReference<>(image)));
        }
        return List.copyOf(result);
    }
}
