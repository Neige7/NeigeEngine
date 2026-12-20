package pers.neige.engine.client.effect.navigation;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Bounded, four-way walking routes. All world queries run on the client tick. */
final class NavigationRoute {
    private static final int MAX_VISITS = 384;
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

    private record Node(@NonNull Cell cell, @Nullable Node parent, int steps, int remaining) {}

    private static final @NonNull Comparator<Node> ORDER = (a, b) -> {
        int order = Integer.compare(a.steps + a.remaining, b.steps + b.remaining);
        return order != 0 ? order : Integer.compare(a.remaining, b.remaining);
    };

    private @Nullable Cell lastGoal;
    private int wait;
    private int farStep;
    private int farWidth;
    @NonNull List<Cell> points = List.of();
    @NonNull String status = "idle";
    @NonNull Reason reason = Reason.NONE;
    int visits;
    int replans;

    void invalidate() {
        points = List.of();
        status = "unreachable";
        reason = Reason.UNKNOWN;
        visits = 0;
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
            if (index >= 0 && standable(start, terrain, points.size() > 1) && clearAhead(terrain)) return;
        }
        if (lastGoal != null) replans++;
        lastGoal = goal;
        farStep = CHECK_STEPS + 1;
        points = find(start, goal, terrain);
        // Keep the width even after trimming. Reducing it while walking can postpone checks of the last steps.
        farWidth = Math.max(CHECK_STEPS, -Math.floorDiv(CHECK_STEPS + 1 - points.size(), SWEEP_ROUNDS));
        if (points.isEmpty()) wait = 20;
        status = points.isEmpty() ? "unreachable" : "active";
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

    private @NonNull List<Cell> find(@NonNull Cell start, @NonNull Cell goal, @NonNull Terrain terrain) {
        visits = 0;
        int estimate = start.estimate(goal);
        if (estimate > MAX_STEPS) {
            reason = Reason.TOO_FAR;
            return List.of();
        }
        reason = Reason.NO_PATH;
        if (!standable(start, terrain, true) || !standable(goal, terrain, false)) return List.of();
        val open = new PriorityQueue<>(ORDER);
        val costs = new HashMap<Cell, Integer>();
        open.add(new Node(start, null, 0, estimate));
        int axis = axisDirection(start, goal, estimate);
        if (axis < 0) costs.put(start, 0);
        while (visits < MAX_VISITS && !open.isEmpty()) {
            visits++;
            val node = open.remove();
            val cell = node.cell;
            if (axis < 0 && node.steps != costs.get(cell)) continue;
            if (cell.equals(goal)) {
                reason = Reason.NONE;
                val result = new Cell[node.steps + 1];
                for (var n = node; n != null; n = n.parent) result[n.steps] = n.cell;
                return List.of(result);
            }
            // The goal is already standable. A horizontal step attains the lower bound, but still costs a dequeue.
            if (node.remaining == 1 && cell.y == goal.y) {
                if (axis < 0) costs.put(goal, node.steps + 1);
                open.add(new Node(goal, node, node.steps + 1, 0));
                continue;
            }
            if (axis < 0) {
                expand(node, goal, terrain, costs, open, -1, NO_LANDING);
                continue;
            }
            // Only the next column on the axis can attain the horizontal lower bound.
            int x = cell.x + Integer.compare(goal.x, cell.x);
            int z = cell.z + Integer.compare(goal.z, cell.z);
            int y = landing(cell, x, z, terrain);
            if (y != NO_LANDING && Math.abs(y - goal.y) < node.remaining) {
                open.add(new Node(new Cell(x, y, z), node, node.steps + 1, node.remaining - 1));
                continue;
            }
            // Keep the dequeued prefix. Expand its deferred exits, including the last forward landing if too high or low.
            for (var prefix = node; prefix != null; prefix = prefix.parent) {
                costs.put(prefix.cell, prefix.steps);
                expand(prefix, goal, terrain, costs, open, axis, prefix == node ? y : NO_LANDING);
            }
            axis = -1;
        }
        if (!open.isEmpty() && reason != Reason.UNKNOWN) reason = Reason.BUDGET;
        return List.of();
    }

    private static int axisDirection(@NonNull Cell start, @NonNull Cell goal, int estimate) {
        if (Math.abs(goal.x - start.x) == estimate) return goal.x > start.x ? 0 : 1;
        if (Math.abs(goal.z - start.z) == estimate) return goal.z > start.z ? 2 : 3;
        return -1;
    }

    private void expand(@NonNull Node node, @NonNull Cell goal, @NonNull Terrain terrain,
                        @NonNull HashMap<Cell, Integer> costs, @NonNull PriorityQueue<Node> open,
                        int knownDirection, int knownY) {
        val cell = node.cell;
        val previous = node.parent == null ? null : node.parent.cell;
        for (int direction = 0; direction < 4; direction++) {
            int x = cell.x + (direction == 0 ? 1 : direction == 1 ? -1 : 0);
            int z = cell.z + (direction == 2 ? 1 : direction == 3 ? -1 : 0);
            // A two-block-tall walker has at most one landing in this column within one step of the current Y.
            if (previous != null && previous.x == x && previous.z == z) continue;
            int y = direction == knownDirection ? knownY : landing(cell, x, z, terrain);
            if (y == NO_LANDING) continue;
            val next = new Cell(x, y, z);
            val cost = costs.get(next);
            if (cost != null && node.steps + 1 >= cost) continue;
            int remaining = next.estimate(goal);
            if (node.steps + 1 + remaining > MAX_STEPS) {
                if (reason != Reason.UNKNOWN) reason = Reason.BUDGET;
                continue;
            }
            costs.put(next, node.steps + 1);
            open.add(new Node(next, node, node.steps + 1, remaining));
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
