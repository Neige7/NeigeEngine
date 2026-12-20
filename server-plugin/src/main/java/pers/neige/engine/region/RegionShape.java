package pers.neige.engine.region;

import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

/** Integer inclusive block bounds for the index. Round shapes use the player's exact position. */
record RegionShape(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, @Nullable Circle circle) {
    private record Circle(double x, double y, double z, double squared, boolean sphere) {}

    boolean contains(double x, double y, double z) {
        if (x < minX || x >= maxX + 1.0 || z < minZ || z >= maxZ + 1.0 || y < minY || y >= maxY + 1.0) return false;
        if (circle == null) return true;
        double dx = x - circle.x, dz = z - circle.z, dy = circle.sphere ? y - circle.y : 0;
        return dx * dx + dz * dz + dy * dy <= circle.squared;
    }

    static @NonNull RegionShape parse(@NonNull ConfigurationSection node) throws IOException {
        val type = node.getString("type", "aabb");
        if (type.equals("aabb") || type.equals("xz-rect")) {
            boolean flat = type.equals("xz-rect");
            val lists = node.contains("from") || node.contains("to");
            if (lists && (node.contains("point-a") || node.contains("point-b") || flat)) {
                throw new IOException("from/to 仅适用于长方体且不可和 point-a/point-b 混用");
            }
            val a = lists ? corner(node, "from") : point(node, "point-a", flat);
            val b = lists ? corner(node, "to") : point(node, "point-b", flat);
            return new RegionShape(Math.min(a[0], b[0]), flat ? Integer.MIN_VALUE : Math.min(a[1], b[1]),
                Math.min(a[2], b[2]), Math.max(a[0], b[0]), flat ? Integer.MAX_VALUE : Math.max(a[1], b[1]),
                Math.max(a[2], b[2]), null);
        }
        boolean sphere = type.equals("sphere");
        boolean vertical = type.equals("cylinder");
        if (!sphere && !vertical && !type.equals("infinite-cylinder")) throw new IOException("未知区域形状 " + type);
        double x = number(node, "center.x"), z = number(node, "center.z");
        double y = sphere ? number(node, "center.y") : 0;
        double r = number(node, "radius");
        if (r <= 0 || r > 30_000_000) throw new IOException("radius 超出有效范围");
        int low = vertical ? integer(node, "min-y") : Integer.MIN_VALUE;
        int high = vertical ? integer(node, "max-y") : Integer.MAX_VALUE;
        if (low > high) throw new IOException("min-y 不能超过 max-y");
        return new RegionShape((int) Math.floor(x - r), low, (int) Math.floor(z - r),
            (int) Math.floor(x + r), high, (int) Math.floor(z + r), new Circle(x, y, z, r * r, sphere));
    }

    private static int @NonNull [] corner(@NonNull ConfigurationSection node, @NonNull String key) throws IOException {
        val coords = node.getList(key);
        if (coords == null || coords.size() != 3 || !(coords.get(0) instanceof Integer x)
            || !(coords.get(1) instanceof Integer y) || !(coords.get(2) instanceof Integer z)) {
            throw new IOException(key + " 应为三个方块整数坐标");
        }
        return new int[] { horizontal(x), y, horizontal(z) };
    }

    private static int @NonNull [] point(@NonNull ConfigurationSection node, @NonNull String path, boolean flat)
        throws IOException {
        return new int[] { horizontal(integer(node, path + ".x")), flat ? 0 : integer(node, path + ".y"),
            horizontal(integer(node, path + ".z")) };
    }

    private static int horizontal(int value) throws IOException {
        if (Math.abs((long) value) > 30_000_000) throw new IOException("水平坐标超出范围");
        return value;
    }

    private static int integer(@NonNull ConfigurationSection node, @NonNull String key) throws IOException {
        if (!node.isInt(key)) throw new IOException(key + " 需要整数");
        return node.getInt(key);
    }

    private static double number(@NonNull ConfigurationSection node, @NonNull String key) throws IOException {
        if (!(node.get(key) instanceof Number value) || !Double.isFinite(value.doubleValue())
            || Math.abs(value.doubleValue()) > 30_000_000) throw new IOException(key + " 需要有效的数值");
        return value.doubleValue();
    }
}
