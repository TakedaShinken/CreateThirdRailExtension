package net.irthirdrail.geometry;

import java.util.ArrayList;
import java.util.List;

/**
 * Plans optional parallel insulated feeder cables beneath the third rail with periodic tap connections
 * to reduce effective electrical resistance under vanilla CEE physics.
 */
public final class FeederLinePlanner {
    public record WireEdge(GridPos a, GridPos b) {
    }

    public record FeederPlan(List<GridPos> feederNodes, List<WireEdge> feederSpans, List<WireEdge> tapSpans) {
    }

    private FeederLinePlanner() {
    }

    public static FeederPlan planFeeder(
            List<GridPos> railNodes,
            int yOffset,
            int tapIntervalBlocks,
            double maxFeederSpan
    ) {
        if (railNodes == null || railNodes.size() < 2) {
            return new FeederPlan(List.of(), List.of(), List.of());
        }
        int depthOffset = yOffset == 0 ? -2 : yOffset;
        int interval = Math.max(8, tapIntervalBlocks);
        double safeSpan = Math.max(8.0, maxFeederSpan);

        List<GridPos> tapRailNodes = new ArrayList<>();
        tapRailNodes.add(railNodes.getFirst());
        double accum = 0.0;
        for (int i = 1; i < railNodes.size(); i++) {
            accum += railNodes.get(i - 1).centerDistanceTo(railNodes.get(i));
            boolean isLast = i == railNodes.size() - 1;
            if (accum >= interval || isLast) {
                if (!tapRailNodes.getLast().equals(railNodes.get(i))) {
                    tapRailNodes.add(railNodes.get(i));
                }
                accum = 0.0;
            }
        }

        List<GridPos> feederNodes = new ArrayList<>();
        List<WireEdge> feederSpans = new ArrayList<>();
        List<WireEdge> tapSpans = new ArrayList<>();

        GridPos prevFeeder = null;
        for (GridPos railNode : tapRailNodes) {
            GridPos feederNode = railNode.offset(0, depthOffset, 0);
            tapSpans.add(new WireEdge(feederNode, railNode));
            if (prevFeeder == null) {
                feederNodes.add(feederNode);
                prevFeeder = feederNode;
            } else {
                List<GridPos> chain = subdivide(prevFeeder, feederNode, safeSpan);
                for (int k = 1; k < chain.size(); k++) {
                    GridPos a = chain.get(k - 1);
                    GridPos b = chain.get(k);
                    if (!a.equals(b)) {
                        feederNodes.add(b);
                        feederSpans.add(new WireEdge(a, b));
                    }
                }
                prevFeeder = feederNode;
            }
        }

        return new FeederPlan(feederNodes, feederSpans, tapSpans);
    }

    private static List<GridPos> subdivide(GridPos a, GridPos b, double maxSpan) {
        List<GridPos> out = new ArrayList<>();
        out.add(a);
        double dist = a.centerDistanceTo(b);
        int hops = Math.max(1, (int) Math.ceil(dist / maxSpan));
        for (int k = 1; k <= hops; k++) {
            double frac = (double) k / hops;
            GridPos next = k == hops
                    ? b
                    : new GridPos(
                    (int) Math.round(a.x() + (b.x() - a.x()) * frac),
                    (int) Math.round(a.y() + (b.y() - a.y()) * frac),
                    (int) Math.round(a.z() + (b.z() - a.z()) * frac)
            );
            if (!out.getLast().equals(next)) {
                out.add(next);
            }
        }
        return out;
    }
}
