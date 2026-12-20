package pers.neige.engine.region;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.schedule.ScheduleManager;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.Condition;

/** Built once per reload and read by player schedulers without touching world or chunk data. */
final class RegionIndex {
    record Trigger(@Nullable Action action, @Nullable Condition condition) {}
    record Task(@NonNull String id, int delay, int period, @Nullable String scheduler, @Nullable Action action,
                @Nullable Condition condition) {
        long nextDue(long now) {
            return scheduler != null ? now + 1 : period == 0 ? Long.MAX_VALUE : now + period;
        }
    }

    record Region(@NonNull String id, @NonNull String world, int priority, int order, @NonNull RegionShape shape,
                  @NonNull Trigger enter, @NonNull Trigger leave, @NonNull List<Task> tasks) {
        boolean beats(@Nullable Region other) {
            return other == null || priority > other.priority || priority == other.priority && order < other.order;
        }
    }

    private static final class Grid {
        private final @NonNull Map<Long, List<Region>> cells = new HashMap<>();
    }

    private final @NonNull Map<String, Map<Integer, Grid>> worlds = new HashMap<>();
    private final @NonNull Map<String, Region> definitions = new LinkedHashMap<>();

    private final @NonNull Set<String> precise = new HashSet<>();
    private final @NonNull ScheduleManager.Batch clocks;

    RegionIndex(@NonNull ScheduleManager.Batch clocks) {
        this.clocks = clocks;
    }

    static @NonNull RegionIndex load(@NonNull ConfigurationSection source, @NonNull Function<Object, Action> compile,
                                     @NonNull Function<String, Condition> condition, @NonNull ScheduleManager.Batch clocks)
        throws IOException {
        val result = new RegionIndex(clocks);
        int order = 0;
        for (val id : source.getKeys(false)) {
            val node = source.getConfigurationSection(id);
            if (node == null || node.contains("enabled") && !node.isBoolean("enabled")) {
                throw new IOException("regions/ 中 " + id + " 的 enabled 应为布尔值");
            }
            if (!node.getBoolean("enabled", true)) continue;
            if (!node.isString("world") || node.getString("world", "").isBlank()
                || node.contains("priority") && !node.isInt("priority")) {
                throw new IOException("regions/ 中 " + id + " 需要世界名称和整数优先级");
            }
            try {
                val shape = RegionShape.parse(node);
                val tasks = new ArrayList<Task>();
                if (node.contains("tasks") && !node.isConfigurationSection("tasks")) throw new IOException("tasks 需要配置节");
                val entries = node.getConfigurationSection("tasks");
                if (entries != null) {
                    for (val key : entries.getKeys(false)) {
                        val task = entries.getConfigurationSection(key);
                        if (key.isBlank() || task == null || !task.contains("actions")) throw new IOException("任务 " + key + " 缺少 ID 或 actions");
                        val scheduler = task.getString("scheduler");
                        if (scheduler != null && (!task.isString("scheduler") || !clocks.contains(scheduler) || task.contains("initial-delay")
                            || task.contains("period"))) throw new IOException("任务 " + key + " 的定时器不存在或混用刻间隔");
                        val guard = task.get("condition");
                        if (guard != null && (!(guard instanceof String script) || script.isBlank())) {
                            throw new IOException("任务 " + key + " 的 condition 应为非空脚本字符串");
                        }
                        tasks.add(new Task(key, ticks(task, "initial-delay"), ticks(task, "period"), scheduler,
                            compile.apply(task.get("actions")), guard == null ? null : condition.apply((String) guard)));
                    }
                }
                // A region may be used exclusively for spatial queries or Bukkit listeners.
                result.add(new Region(id, node.getString("world", ""), node.getInt("priority"), order++, shape,
                    trigger(node, "enter", compile, condition), trigger(node, "leave", compile, condition), List.copyOf(tasks)));
            } catch (IOException error) {
                throw new IOException("regions/ 中 " + id + " " + error.getMessage(), error);
            }
        }
        return result;
    }

    private static @NonNull Trigger trigger(@NonNull ConfigurationSection node, @NonNull String phase,
                                            @NonNull Function<Object, Action> compile,
                                            @NonNull Function<String, Condition> condition) throws IOException {
        val legacy = node.get("actions." + phase);
        val direct = node.get(phase + "-actions");
        if (legacy != null && direct != null) throw new IOException("请勿重复声明 " + phase + " 动作");
        val action = direct == null ? legacy : direct;
        val guard = node.get(phase + "-condition");
        if (guard != null && (!(guard instanceof String text) || text.isBlank() || action == null)) {
            throw new IOException(phase + "-condition 需要脚本字符串和对应动作");
        }
        return new Trigger(action == null ? null : compile.apply(action), guard == null ? null : condition.apply((String) guard));
    }

    private static int ticks(@NonNull ConfigurationSection node, @NonNull String key) throws IOException {
        if (!node.contains(key)) return 0;
        if (!node.isInt(key) || node.getInt(key) < 0) throw new IOException(key + " 需要非负整数");
        return node.getInt(key);
    }

    boolean precise(@NonNull String world) {
        return precise.contains(world);
    }

    long count(@NonNull String scheduler) {
        return clocks.count(scheduler);
    }

    private void add(@NonNull Region region) {
        definitions.put(region.id(), region);
        // One chunk for small regions. Larger regions fit at most two cells on each axis.
        val shape = region.shape;
        if (shape.circle() != null) precise.add(region.world);
        int span = Math.max(shape.maxX() - shape.minX(), shape.maxZ() - shape.minZ());
        int shift = Math.max(4, Integer.SIZE - Integer.numberOfLeadingZeros(span));
        val grid = worlds.computeIfAbsent(region.world, ignored -> new HashMap<>())
            .computeIfAbsent(shift, ignored -> new Grid());
        for (int x = shape.minX() >> shift; x <= shape.maxX() >> shift; x++) {
            for (int z = shape.minZ() >> shift; z <= shape.maxZ() >> shift; z++) {
                grid.cells.computeIfAbsent(key(x, z), ignored -> new ArrayList<>()).add(region);
            }
        }
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    boolean empty() {
        return worlds.isEmpty();
    }

    @NonNull List<String> ids() {
        return List.copyOf(definitions.keySet());
    }

    boolean contains(@NonNull String id, @NonNull String world, double x, double y, double z) {
        val region = definitions.get(id);
        return region != null && region.world.equals(world) && Double.isFinite(x) && Double.isFinite(y)
            && Double.isFinite(z) && region.shape.contains(x, y, z);
    }

    @Nullable Region find(@NonNull String world, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        val grids = worlds.get(world);
        if (grids == null) return null;
        Region best = null;
        for (val entry : grids.entrySet()) {
            int shift = entry.getKey();
            val candidates = entry.getValue().cells.get(key((int) Math.floor(x) >> shift, (int) Math.floor(z) >> shift));
            if (candidates == null) continue;
            for (val region : candidates) {
                if (region.beats(best) && region.shape.contains(x, y, z)) best = region;
            }
        }
        return best;
    }
}
