package pers.neige.engine.client.effect.navigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Bounded, four-way walking routes. All world queries run on the client tick. */
@NoArgsConstructor(force = true)
@RequiredArgsConstructor
final class NavigationRoute {
    static final int MAX_VISITS = 384;
    private static final int CHECK_STEPS = 4;
    private static final int SWEEP_ROUNDS = 15;
    private static final int NO_LANDING = Integer.MIN_VALUE;
    static final int MAX_STEPS = 160;

    enum Block { OPEN, FLOOR, BLOCKED, UNKNOWN, HAZARD_OPEN, HAZARD_FLOOR, TOP_SLAB }
    enum Reason { NONE, TOO_FAR, BUDGET, UNKNOWN, NO_PATH }

    interface Terrain {
        @NonNull Block at(int x, int y, int z);
    }

    record Cell(int x, int y, int z) {
        int estimate(@NonNull Cell other) {
            return Math.max(Math.abs(x - other.x) + Math.abs(z - other.z), Math.abs(y - other.y));
        }
    }

    @RequiredArgsConstructor
    private static final class Node {
        @NonNull Cell cell;
        int remaining;
        @Nullable Node parent;
        int steps;
        @Nullable Node nextInBucket;
    }

    // Only immutable coordinates escape into the rendered route. Never cache terrain or world references.
    private static final class Search implements AutoCloseable {
        private static final @NonNull ThreadLocal<Search> LOCAL = ThreadLocal.withInitial(Search::new);
        private static final int BUCKETS = 256;
        private final @NonNull Node[] nodes = new Node[BUCKETS];
        private final @NonNull PriorityQueue<Node> open = new PriorityQueue<>(ORDER);
        private final @NonNull List<Node> pool = new ArrayList<>();
        private int used;

        static @NonNull Search acquire() {
            val search = LOCAL.get();
            return search.used == 0 ? search : new Search();
        }

        @NonNull Node node(@NonNull Cell cell, @Nullable Node parent, int remaining) {
            if (used == pool.size()) pool.add(new Node(cell));
            val node = pool.get(used++);
            node.cell = cell;
            node.parent = parent;
            node.steps = parent == null ? 0 : parent.steps + 1;
            node.remaining = remaining;
            return node;
        }

        @Override
        public void close() {
            open.clear();
            Arrays.fill(nodes, null);
            used = 0;
        }

        private static int index(int x, int y, int z) {
            return ((x * 31 + y) * 31 + z) & (BUCKETS - 1);
        }

        @Nullable Node get(int x, int y, int z) {
            for (var n = nodes[index(x, y, z)]; n != null; n = n.nextInBucket) {
                if (n.cell.x == x && n.cell.y == y && n.cell.z == z) return n;
            }
            return null;
        }

        void remember(@NonNull Node node) {
            int slot = index(node.cell.x, node.cell.y, node.cell.z);
            node.nextInBucket = nodes[slot];
            nodes[slot] = node;
        }
    }

    private static final @NonNull Comparator<Node> ORDER = (a, b) -> {
        int order = Integer.compare(a.steps + a.remaining, b.steps + b.remaining);
        return order != 0 ? order : Integer.compare(a.remaining, b.remaining);
    };

    private final boolean allowCorridor;
    private boolean longRange;
    @Nullable Cell frontier;
    private int retryChecks;
    private @Nullable Cell lastGoal;
    private int wait;
    private int farStep;
    private int farWidth;
    @NonNull List<Cell> points = List.of();
    @NonNull String status = "idle";
    @NonNull Reason reason = Reason.NONE;
    int visits;
    int regions;
    int replans;

    @Nullable Cell endpoint(@NonNull Cell goal) {
        if (!goal.equals(lastGoal) || points.isEmpty()) return null;
        return points.get(points.size() - 1);
    }

    void invalidate() {
        points = List.of();
        status = "unreachable";
        reason = Reason.UNKNOWN;
        visits = 0;
        regions = 0;
        frontier = null;
        wait = 0;
    }

    void update(@NonNull Cell start, @NonNull Cell goal, double distance, double radius, @NonNull Terrain terrain) {
        if (distance <= radius) {
            status = "arrived";
            reason = Reason.NONE;
            points = List.of();
            return;
        }
        if (wait > 0 && --wait > 0) return;
        wait = 5;
        if (goal.equals(lastGoal)) {
            int index = points.indexOf(start);
            if (index > 0) {
                points = points.subList(index, points.size());
                farStep = Math.max(CHECK_STEPS + 1, farStep - index);
            }
            if (index >= 0 && !needsExtension(index, terrain)
                && standable(start, terrain, points.size() > 1) && clearAhead(terrain)) return;
        }
        if (lastGoal != null) replans++;
        lastGoal = goal;
        farStep = CHECK_STEPS + 1;
        regions = 0;
        frontier = null;
        int estimate = start.estimate(goal);
        if (allowCorridor && estimate > MAX_STEPS) longRange = true;
        // Keep guiding through the last unloaded stretch after crossing back inside the local radius.
        if (longRange && (estimate > MAX_STEPS || terrain.at(goal.x, goal.y, goal.z) == Block.UNKNOWN)) {
            points = new NavigationCorridor().plan(this, start, goal, terrain);
        } else {
            points = find(start, goal, terrain, MAX_VISITS);
        }
        // Keep the width even after trimming. Reducing it while walking can postpone checks of the last steps.
        farWidth = Math.max(CHECK_STEPS, -Math.floorDiv(CHECK_STEPS + 1 - points.size(), SWEEP_ROUNDS));
        if (points.isEmpty()) wait = 20;
        status = points.isEmpty() ? "unreachable" : goal.equals(points.get(points.size() - 1)) ? "active" : "partial";
        // Retry a blocked crossing after 20 ticks. A complete window needs no stationary replans.
        retryChecks = points.size() <= NavigationCorridor.HORIZON ? 4 : 0;
    }

    private boolean needsExtension(int index, @NonNull Terrain terrain) {
        if (!status.equals("partial")) return false;
        if (points.size() == 1) return true;
        if (frontier != null) return terrain.at(frontier.x, frontier.y, frontier.z) != Block.UNKNOWN;
        if (index > 0 && points.size() <= NavigationCorridor.STRIDE + 1) return true;
        return retryChecks > 0 && --retryChecks == 0;
    }

    private boolean clearAhead(@NonNull Terrain terrain) {
        if (!clearSteps(1, CHECK_STEPS, terrain)) return false;
        if (points.size() <= CHECK_STEPS + 1) return true;
        // Recheck the immediate path each time and rotate through one more section further ahead.
        if (!clearSteps(farStep, farWidth, terrain)) return false;
        farStep += farWidth;
        if (farStep >= points.size()) farStep = CHECK_STEPS + 1;
        return true;
    }

    private boolean clearSteps(int first, int width, @NonNull Terrain terrain) {
        for (int i = first; i < Math.min(points.size(), first + width); i++) {
            val to = points.get(i);
            if (to.y != landing(points.get(i - 1), to.x, to.z, terrain)) return false;
        }
        return true;
    }

    @NonNull List<Cell> find(@NonNull Cell start, @NonNull Cell goal, @NonNull Terrain terrain, int limit) {
        visits = 0;
        int estimate = start.estimate(goal);
        if (estimate > MAX_STEPS) {
            reason = Reason.TOO_FAR;
            return List.of();
        }
        reason = Reason.NO_PATH;
        if (!standable(start, terrain, true) || !standable(goal, terrain, false)) return List.of();
        // Follow the horizontal lower bound, X then Z. A complete prefix is already a shortest route.
        int corner = Math.abs(goal.x - start.x);
        int span = corner + Math.abs(goal.z - start.z);
        val prefix = new Cell[span == estimate ? span + 1 : 1];
        prefix[0] = start;
        int forward = NO_LANDING;
        visits = 1;
        while (visits < prefix.length) {
            val cell = prefix[visits - 1];
            int remaining = prefix.length - visits;
            if (remaining == 1 && cell.y == goal.y) {
                prefix[visits++] = goal;
                break;
            }
            int x = visits <= corner ? cell.x + Integer.compare(goal.x, cell.x) : cell.x;
            int z = visits <= corner ? cell.z : cell.z + Integer.compare(goal.z, cell.z);
            forward = landing(cell, x, z, terrain);
            if (forward == NO_LANDING || Math.abs(forward - goal.y) >= remaining) break;
            prefix[visits++] = new Cell(x, forward, z);
        }
        if (visits == estimate + 1) {
            reason = Reason.NONE;
            return List.of(prefix);
        }

        try (val search = Search.acquire()) {
            var node = search.node(start, null, estimate);
            for (int i = 1; i < visits; i++) node = search.node(prefix[i], node, estimate - i);
            // Retain all exits on both legs, including a forward landing outside the lower bound.
            for (var step = node; step != null; step = step.parent) {
                search.remember(step);
                int direction = span != estimate ? -1 : step.steps < corner
                    ? (goal.x > start.x ? 0 : 1) : (goal.z > start.z ? 2 : 3);
                expand(step, goal, terrain, search, direction, step == node ? forward : NO_LANDING);
            }
            while (visits < limit && !search.open.isEmpty()) {
                visits++;
                node = search.open.remove();
                if (node.cell.equals(goal)) return path(node, search);
                if (node.remaining == 1 && node.cell.y == goal.y) {
                    search.open.add(search.node(goal, node, 0));
                    continue;
                }
                expand(node, goal, terrain, search, -1, NO_LANDING);
            }
            if (!search.open.isEmpty() && reason != Reason.UNKNOWN) reason = Reason.BUDGET;
            return List.of();
        }
    }

    private @NonNull List<Cell> path(@NonNull Node end, @NonNull Search search) {
        reason = Reason.NONE;
        val result = new Cell[end.steps + 1];
        boolean changed = false;
        for (var n = end; n != null;) {
            int i = n.steps;
            val cell = n.cell;
            result[i] = cell;
            var parent = n.parent;
            // Continue backwards in a straight line only through verified, level, equally short alternatives.
            if (parent != null && i < end.steps) {
                val next = result[i + 1];
                if (cell.y == next.y && turns(parent.cell, next)) {
                    val straight = search.get(2 * cell.x - next.x, cell.y, 2 * cell.z - next.z);
                    if (straight != null && straight.steps == i - 1) {
                        parent = straight;
                        changed = true;
                    }
                }
            }
            n = parent;
        }
        if (changed && !simpler(end, result)) {
            for (var n = end; n != null; n = n.parent) result[n.steps] = n.cell;
        }
        return List.of(result);
    }

    private static boolean turns(@NonNull Cell before, @NonNull Cell after) {
        return before.x != after.x && before.z != after.z;
    }

    // A local shortcut can introduce a worse turn further back. Compare the complete routes.
    private static boolean simpler(@NonNull Node end, @NonNull Cell[] route) {
        int bends = 0, climbs = 0;
        for (var n = end; n.parent != null; n = n.parent) {
            int i = n.steps;
            if (route[i].y > route[i - 1].y) climbs++;
            if (n.cell.y > n.parent.cell.y) climbs--;
            val before = n.parent.parent;
            if (before == null) continue;
            if (turns(route[i - 2], route[i])) bends++;
            if (turns(before.cell, n.cell)) bends--;
        }
        return bends < 0 && climbs <= 0;
    }

    private void expand(@NonNull Node node, @NonNull Cell goal, @NonNull Terrain terrain,
                        @NonNull Search search, int knownDirection, int knownY) {
        val cell = node.cell;
        val previous = node.parent == null ? null : node.parent.cell;
        for (int direction = 0; direction < 4; direction++) {
            int x = cell.x + (direction == 0 ? 1 : direction == 1 ? -1 : 0);
            int z = cell.z + (direction == 2 ? 1 : direction == 3 ? -1 : 0);
            // A two-block-tall walker has at most one landing in this column within one step of the current Y.
            if (previous != null && previous.x == x && previous.z == z) continue;
            // A level landing is independent of the approach. Height changes still need both columns checked.
            int y = cell.y;
            var known = search.get(x, y, z);
            if (known == null) {
                y = direction == knownDirection ? knownY : landing(cell, x, z, terrain);
                if (y == NO_LANDING) continue;
                if (y != cell.y) known = search.get(x, y, z);
            }
            if (known != null) {
                if (node.steps + 1 >= known.steps) continue;
                // The estimate is consistent. Only a queued node can improve, never one already expanded.
                search.open.remove(known);
                known.parent = node;
                known.steps = node.steps + 1;
                search.open.add(known);
                continue;
            }
            val next = new Cell(x, y, z);
            int remaining = next.estimate(goal);
            if (node.steps + 1 + remaining > MAX_STEPS) {
                if (reason != Reason.UNKNOWN) reason = Reason.BUDGET;
                continue;
            }
            val discovered = search.node(next, node, remaining);
            search.remember(discovered);
            search.open.add(discovered);
        }
    }

    private @NonNull Block read(@NonNull Terrain terrain, int x, int y, int z) {
        val block = terrain.at(x, y, z);
        if (block == Block.UNKNOWN) reason = Reason.UNKNOWN;
        return block;
    }

    // Only the space the player already occupies can be hazardous while leaving it.
    private boolean standable(@NonNull Cell cell, @NonNull Terrain terrain, boolean escaping) {
        val floor = read(terrain, cell.x, cell.y - 1, cell.z);
        if (floor != Block.FLOOR && floor != Block.TOP_SLAB && !(escaping && floor == Block.HAZARD_FLOOR)) return false;
        val feet = read(terrain, cell.x, cell.y, cell.z);
        if (feet != Block.OPEN && !(escaping && feet == Block.HAZARD_OPEN)) return false;
        val head = read(terrain, cell.x, cell.y + 1, cell.z);
        return head == Block.OPEN || escaping && head == Block.HAZARD_OPEN;
    }

    private int landing(@NonNull Cell from, int x, int z, @NonNull Terrain terrain) {
        int y = from.y;
        val feet = read(terrain, x, y, z);
        if (feet != Block.OPEN && feet != Block.FLOOR) return NO_LANDING;
        if (read(terrain, x, y + 1, z) != Block.OPEN) return NO_LANDING;
        if (feet == Block.FLOOR) {
            return read(terrain, x, y + 2, z) == Block.OPEN && read(terrain, from.x, y + 2, from.z) == Block.OPEN
                && canChangeHeight(from, terrain) ? y + 1 : NO_LANDING;
        }
        val below = read(terrain, x, y - 1, z);
        if (below == Block.FLOOR || below == Block.TOP_SLAB) return y;
        return below == Block.OPEN && read(terrain, x, y - 2, z) == Block.FLOOR
            && canChangeHeight(from, terrain) ? y - 1 : NO_LANDING;
    }

    // Slabs support level walking only. Recheck the source just for an otherwise valid height change.
    private boolean canChangeHeight(@NonNull Cell from, @NonNull Terrain terrain) {
        val floor = read(terrain, from.x, from.y - 1, from.z);
        return floor == Block.FLOOR || floor == Block.HAZARD_FLOOR;
    }
}
