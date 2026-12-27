package net.irthirdrail.geometry;

import java.util.ArrayList;
import java.util.List;

/**
 * Plans insulated bypass cable paths (underground or under-bridge deck) across junctions,
 * crossovers, crossings, and station side switches.
 */
public final class BypassPathPlanner {
    public static final double DEFAULT_MAX_BYPASS_SPAN = 24.0;

    private BypassPathPlanner() {
    }

    /**
     * Returns an ordered list of node positions starting at {@code from} and ending at {@code to},
     * routed via intermediate relay connectors at {@code min(from.y, to.y) + yOffset}.
     */
    public static List<GridPos> planBypass(GridPos from, GridPos to, int yOffset, double maxWireSpan) {
        if (from.equals(to)) {
            return List.of(from);
        }
        double safeSpan = Math.max(4.0, maxWireSpan);
        int depthOffset = yOffset == 0 ? -2 : yOffset;
        int bypassY = Math.min(from.y(), to.y()) + depthOffset;

        GridPos underFrom = new GridPos(from.x(), bypassY, from.z());
        GridPos underTo = new GridPos(to.x(), bypassY, to.z());

        List<GridPos> result = new ArrayList<>();
        addDistinct(result, from);
        addInterpolatedChain(result, from, underFrom, safeSpan);
        addInterpolatedChain(result, underFrom, underTo, safeSpan);
        addInterpolatedChain(result, underTo, to, safeSpan);
        return result;
    }

    private static void addInterpolatedChain(List<GridPos> out, GridPos start, GridPos end, double maxSpan) {
        double dist = start.centerDistanceTo(end);
        if (dist < 1.0E-6) {
            return;
        }
        int hops = Math.max(1, (int) Math.ceil(dist / maxSpan));
        // Ensure discrete block rounding does not push any hop over maxSpan
        while (hops < 64 && exceedsAfterRounding(start, end, hops, maxSpan)) {
            hops++;
        }
        for (int k = 1; k <= hops; k++) {
            double frac = (double) k / hops;
            int x = k == hops ? end.x() : (int) Math.round(start.x() + (end.x() - start.x()) * frac);
            int y = k == hops ? end.y() : (int) Math.round(start.y() + (end.y() - start.y()) * frac);
            int z = k == hops ? end.z() : (int) Math.round(start.z() + (end.z() - start.z()) * frac);
            addDistinct(out, new GridPos(x, y, z));
        }
    }

    private static boolean exceedsAfterRounding(GridPos start, GridPos end, int hops, double maxSpan) {
        GridPos prev = start;
        for (int k = 1; k <= hops; k++) {
            double frac = (double) k / hops;
            GridPos next = k == hops
                    ? end
                    : new GridPos(
                    (int) Math.round(start.x() + (end.x() - start.x()) * frac),
                    (int) Math.round(start.y() + (end.y() - start.y()) * frac),
                    (int) Math.round(start.z() + (end.z() - start.z()) * frac)
            );
            if (prev.centerDistanceTo(next) > maxSpan + 1.0E-6) {
                return true;
            }
            prev = next;
        }
        return false;
    }

    private static void addDistinct(List<GridPos> list, GridPos pos) {
        if (list.isEmpty() || !list.getLast().equals(pos)) {
            list.add(pos);
        }
    }
}
