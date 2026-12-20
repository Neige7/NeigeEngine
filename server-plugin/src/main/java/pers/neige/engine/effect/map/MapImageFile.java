package pers.neige.engine.effect.map;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import lombok.NonNull;
import lombok.val;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import pers.neige.engine.common.network.MapImage;
import pers.neige.engine.common.resource.ResourceHash;

/** One version per source file, shared by all map IDs declared in it. */
public final class MapImageFile {
    private final @NonNull Path path;
    private volatile @NonNull String fingerprint;

    MapImageFile(@NonNull Path source) throws IOException {
        path = source.toRealPath();
        fingerprint = ResourceHash.sha256(Files.readAllBytes(path));
    }

    public @NonNull String fingerprint() { return fingerprint; }

    private byte @NonNull [] checkedBytes(@NonNull String expected) throws IOException {
        if (!fingerprint.equals(expected) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
            || !path.toRealPath().equals(path)) throw conflict();
        val bytes = Files.readAllBytes(path);
        if (!ResourceHash.sha256(bytes).equals(expected)) throw conflict();
        return bytes;
    }

    public byte @NonNull [] prepare(@NonNull String expected, @NonNull String id, @NonNull MapImage old,
                             @NonNull MapImage next) throws IOException {
        val input = new String(checkedBytes(expected), StandardCharsets.UTF_8);
        return patch(input, id, old, next).getBytes(StandardCharsets.UTF_8);
    }

    public synchronized void save(@NonNull String expected, byte @NonNull [] changed) throws IOException {
        val temporary = Files.createTempFile(path.getParent(), ".map-", ".tmp");
        try {
            Files.write(temporary, changed);
            checkedBytes(expected);
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            fingerprint = ResourceHash.sha256(changed);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static @NonNull IOException conflict() {
        return new IOException("地图文件已变化，请重载并重新校准");
    }

    private static @NonNull Node child(@NonNull Node parent, @NonNull String key) throws IOException {
        if (!(parent instanceof MappingNode map) || parent.getAnchor() != null) throw conflict();
        Node found = null;
        for (val pair : map.getValue()) {
            if (pair.getKeyNode() instanceof ScalarNode name && name.getValue().equals(key)) {
                if (found != null) throw conflict();
                found = pair.getValueNode();
            }
        }
        if (found == null) throw conflict();
        return found;
    }

    private record Edit(int start, int end, @NonNull String text) {}

    private static @NonNull Edit offset(@NonNull String source, @NonNull Node node, double old, double next) throws IOException {
        if (!(node instanceof ScalarNode number) || node.getAnchor() != null || !number.isPlain()) throw conflict();
        // SnakeYAML counts Unicode code points whereas String offsets count UTF-16 code units.
        int start = source.offsetByCodePoints(0, node.getStartMark().getIndex());
        int end = source.offsetByCodePoints(0, node.getEndMark().getIndex());
        val literal = source.substring(start, end);
        if (!literal.matches("[-+]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][-+]?[0-9]+)?")
            || Double.parseDouble(literal) != old) throw conflict();
        return new Edit(start, end, old == next ? literal : BigDecimal.valueOf(next).stripTrailingZeros().toPlainString());
    }

    static @NonNull String patch(@NonNull String source, @NonNull String id, @NonNull MapImage old,
                                 @NonNull MapImage next) throws IOException {
        val bom = source.startsWith("\ufeff") ? "\ufeff" : "";
        val text = source.substring(bom.length());
        val root = new Yaml().compose(new StringReader(text));
        val image = child(child(root, id), "image");
        val x = offset(text, child(image, "offset-x"), old.x(), next.x());
        val z = offset(text, child(image, "offset-z"), old.z(), next.z());
        val first = x.start < z.start ? x : z;
        val last = first == x ? z : x;
        if (first.end > last.start) throw conflict();
        return bom + text.substring(0, first.start) + first.text + text.substring(first.end, last.start)
            + last.text + text.substring(last.end);
    }
}
