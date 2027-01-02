package pers.neige.engine.client.effect.navigation;

import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.MAX_VISITS;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

/** One planning pass. Region anchors suggest a corridor, only verified walking steps can be displayed. */
final class NavigationCorridor {
    static final int STRIDE = 16;
    private static final int MAX_REGIONS = 48;
    static final int HORIZON = 16 * STRIDE;
    private static final int LEG_VISITS = 64;

    private record Region(@NonNull Cell cell, @Nullable Region parent, int cost, int remaining) {}
    private record Edge(@NonNull Cell from, @NonNull Cell to) {}

    private final @NonNull Map<Edge, List<Cell>> legs = new HashMap<>();
    private int visits;
    private int regions;
    private boolean unknown;
    private boolean limited;
    private @Nullable Cell frontier;

    @NonNull List<Cell> plan(@NonNull NavigationRoute route, @NonNull Cell start, @NonNull Cell goal,
                             @NonNull Terrain terrain) {
        List<Cell> best = List.of();
        int closest = start.estimate(goal);
        while (regions < MAX_REGIONS && visits + STRIDE < MAX_VISITS) {
            val end = corridor(start, goal, terrain);
            if (end == null) break;
            val way = new ArrayDeque<Cell>();
            for (var step = end; step.parent != null; step = step.parent) way.push(step.cell);
            val result = new ArrayList<Cell>();
            result.add(start);
            boolean failed = false;
            while (!way.isEmpty()) {
                val edge = new Edge(result.get(result.size() - 1), way.pop());
                var leg = legs.get(edge);
                if (leg == null) {
                    int left = Math.min(LEG_VISITS, MAX_VISITS - visits);
                    if (left <= edge.from.estimate(edge.to)) {
                        limited = true;
                        break;
                    }
                    leg = route.find(edge.from, edge.to, terrain, left);
                    visits += route.visits;
                    unknown |= route.reason == Reason.UNKNOWN;
                    limited |= route.reason == Reason.BUDGET;
                    legs.put(edge, leg);
                }
                if (leg.isEmpty()) {
                    // Block this crossing and try a different corridor, reusing confirmed legs this tick.
                    failed = true;
                    break;
                }
                result.addAll(leg.subList(1, leg.size()));
            }
            val last = result.get(result.size() - 1);
            int remaining = last.estimate(goal);
            if (remaining < closest) {
                closest = remaining;
                best = result;
                route.frontier = last.equals(end.cell) ? frontier : null;
            }
            if (!failed) break;
        }
        route.visits = visits;
        route.regions = regions;
        if (!best.isEmpty()) {
            route.reason = Reason.NONE;
            return withoutLoops(best);
        }
        route.reason = unknown ? Reason.UNKNOWN : limited || regions >= MAX_REGIONS || visits + STRIDE >= MAX_VISITS
            ? Reason.BUDGET : Reason.NO_PATH;
        return List.of();
    }

    // Two valid legs can visit the same cell on either side of an anchor. Skip straight to its last visit.
    private static @NonNull List<Cell> withoutLoops(@NonNull List<Cell> path) {
        int steps = path.size() - 1;
        if (steps == path.get(0).estimate(path.get(steps))) return List.copyOf(path);
        val last = new HashMap<Cell, Integer>();
        for (int i = 0; i <= steps; i++) last.put(path.get(i), i);
        int size = 0;
        for (int i = 0; i <= steps; i++) {
            val cell = path.get(i);
            path.set(size++, cell);
            i = last.get(cell);
        }
        return List.copyOf(path.subList(0, size));
    }

    private @Nullable Region corridor(@NonNull Cell start, @NonNull Cell goal, @NonNull Terrain terrain) {
        frontier = null;
        val open = new PriorityQueue<>(Comparator.comparingInt((Region r) -> r.cost + r.remaining)
            .thenComparingInt(Region::remaining));
        val seen = new HashSet<Cell>();
        open.add(new Region(start, null, 0, start.estimate(goal)));
        Region closest = null;
        while (!open.isEmpty() && regions < MAX_REGIONS) {
            val region = open.remove();
            val from = region.cell;
            if (!seen.add(from)) continue;
            regions++;
            if (closest == null || region.remaining < closest.remaining) closest = region;
            if (from.equals(goal) || region.cost >= HORIZON) return region;
            // Refine the last region directly, including its corners. Snapping to another anchor can overshoot.
            if (region.cost + region.remaining <= HORIZON && Math.abs(from.x() - goal.x()) <= STRIDE
                && Math.abs(from.z() - goal.z()) <= STRIDE && Math.abs(from.y() - goal.y()) <= STRIDE
                && !legs.containsKey(new Edge(from, goal))) {
                if (terrain.at(goal.x(), goal.y(), goal.z()) != UNKNOWN) {
                    return new Region(goal, region, region.cost + region.remaining, 0);
                }
                unknown = true;
                frontier = goal;
                return region;
            }
            for (int side = 0; side < 4; side++) {
                int x = from.x() + (side == 0 ? STRIDE : side == 1 ? -STRIDE : 0);
                int z = from.z() + (side == 2 ? STRIDE : side == 3 ? -STRIDE : 0);
                val feet = terrain.at(x, from.y(), z);
                if (feet == UNKNOWN) {
                    unknown = true;
                    // Stop at the last known region on the way out of the client's view.
                    val missing = new Cell(x, from.y(), z);
                    if (region.parent != null && missing.estimate(goal) < region.remaining
                        && region.remaining < start.estimate(goal)) {
                        frontier = missing;
                        return region;
                    }
                    continue;
                }
                val next = anchor(terrain, x, from.y(), z, feet == FLOOR || feet == TOP_SLAB);
                if (next == null || seen.contains(next)) continue;
                val known = legs.get(new Edge(from, next));
                if (known == null || !known.isEmpty()) {
                    open.add(new Region(next, region, region.cost + STRIDE, next.estimate(goal)));
                }
            }
        }
        // Even a sealed region or an exhausted coarse budget can leave a useful corridor to refine.
        return closest;
    }

    // Probe a single column per region. Support, headroom and all intermediate columns are checked by find().
    private static @Nullable Cell anchor(@NonNull Terrain terrain, int x, int y, int z, boolean raised) {
        for (int i = 0; i <= STRIDE; i++, y += raised ? 1 : -1) {
            val floor = terrain.at(x, y - 1, z);
            if ((floor == FLOOR || floor == TOP_SLAB) && terrain.at(x, y, z) == OPEN) return new Cell(x, y, z);
        }
        return null;
    }
}
