package pers.neige.engine.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/** A read-only directory snapshot. Neither a manifest nor a resource id chooses a filesystem path. */
record LocalPackFiles(Path game, Path root, Map<String, Set<String>> assets) {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]+");

    static @Nullable LocalPackFiles find(Path directory) throws IOException {
        Path game = directory.toRealPath();
        Path config = game.resolve("neige-engine/local-pack.properties");
        String path = "neige-engine/local-pack";
        if (!Files.notExists(config, LinkOption.NOFOLLOW_LINKS)) {
            if (!safe(game, config, false)) return null;
            var properties = new Properties();
            try (var reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            path = properties.getProperty("path", "").trim();
        }
        if (path.isEmpty() || path.contains(":") || path.contains("\\")) return null;
        Path relative = Path.of(path);
        if (relative.isAbsolute()) return null;
        for (Path part : relative) if (part.toString().equals("..")) return null;
        Path root = game.resolve(relative).normalize();
        Path cache = game.resolve("neige-engine/resources");
        if (root.startsWith(cache) || cache.startsWith(root) || !safe(game, root.resolve("assets"), true)) return null;
        Path metadata = root.resolve("pack.mcmeta");
        if (!Files.notExists(metadata, LinkOption.NOFOLLOW_LINKS) && !safe(game, metadata, false)) return null;

        var assets = new HashMap<String, Set<String>>();
        Path base = root.resolve("assets");
        Files.walkFileTree(base, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return attrs.isOther() || attrs.isSymbolicLink() ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                Path key = base.relativize(file);
                if (attrs.isRegularFile() && !attrs.isOther() && !attrs.isSymbolicLink() && key.getNameCount() >= 2) {
                    String namespace = key.getName(0).toString();
                    String name = key.subpath(1, key.getNameCount()).toString().replace(file.getFileSystem().getSeparator(), "/");
                    if (NAMESPACE.matcher(namespace).matches() && NAME.matcher(name).matches()) {
                        assets.computeIfAbsent(namespace, ignored -> new HashSet<>()).add(name);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });
        assets.replaceAll((namespace, files) -> Set.copyOf(files));
        return assets.isEmpty() ? null : new LocalPackFiles(game, root, Map.copyOf(assets));
    }

    private static boolean safe(Path game, Path target, boolean directory) throws IOException {
        if (!target.startsWith(game)) return false;
        Path current = game;
        for (Path part : game.relativize(target)) {
            current = current.resolve(part);
            if (Files.notExists(current, LinkOption.NOFOLLOW_LINKS)) return false;
            var attrs = Files.readAttributes(current, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attrs.isSymbolicLink() || attrs.isOther()) return false;
            boolean folder = directory || !current.equals(target);
            if (folder ? !attrs.isDirectory() : !attrs.isRegularFile()) return false;
        }
        return target.toRealPath().equals(target);
    }

    InputStream open(String key) throws IOException {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root) || !safe(game, target, false)) throw new IOException("Invalid local resource");
        return Files.newInputStream(target, LinkOption.NOFOLLOW_LINKS);
    }
}
