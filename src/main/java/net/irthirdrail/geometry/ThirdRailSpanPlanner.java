package net.irthirdrail.geometry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure-Java third-rail support node & span planner respecting CEE's maximum span length
 * and rail_contact_shoe lateral/vertical chord tolerances.
 */
public final class ThirdRailSpanPlanner {
    public static final double DEFAULT_LATERAL_OFFSET = 2.0;
    public static final double DEFAULT_MAX_SPAN_LENGTH = 7.0;
    public static final double DEFAULT_MAX_CHORD_ERROR = 0.35;
    public static final double DEFAULT_MAX_VERTICAL_ERROR = 0.35;
    private static final double MIN_ADAPTIVE_STEP = 1.0;

    public record PlannedNode(double arcS, GridPos blockPos, TrackPoint idealPos, int sideSign) {
    }

    public record PlannedRun(List<PlannedNode> nodes) {
    }

    private ThirdRailSpanPlanner() {
    }

    public static List<PlannedNode> planContinuousRun(
            List<TrackPoint> centerline,
            int sideSign,
            double lateralOffset,
            double maxSpanLength,
            double maxChordError
    ) {
        Polyline poly = Polyline.of(centerline);
        double totalLength = poly.length();
        if (poly.points.length == 0) {
            return List.of();
        }
        int sign = sideSign < 0 ? -1 : 1;
        if (totalLength < 0.5) {
            return List.of(sampleNode(poly, 0.0, sign, lateralOffset));
        }

        double safeMaxSpan = Math.max(2.0, maxSpanLength);
        double safeChordErr = Math.max(0.1, maxChordError);

        // Fast path: uniform division if every span satisfies both discrete distance and chord error.
        int minSpans = Math.max(1, (int) Math.ceil(totalLength / safeMaxSpan - 1.0E-9));
        List<PlannedNode> uniform = tryUniformPlan(poly, 0.0, totalLength, minSpans, sign, lateralOffset, safeMaxSpan, safeChordErr);
        if (uniform != null) {
            return deduplicateAdjacent(uniform);
        }

        // Adaptive subdivision for tight curves, diagonals, and elevation transitions.
        List<PlannedNode> nodes = new ArrayList<>();
        double curS = 0.0;
        PlannedNode curNode = sampleNode(poly, curS, sign, lateralOffset);
        nodes.add(curNode);

        while (curS < totalLength - 1.0E-4) {
            double targetMax = Math.min(totalLength, curS + safeMaxSpan);
            double chosenS = chooseNextS(poly, curS, targetMax, curNode, sign, lateralOffset, safeMaxSpan, safeChordErr);
            if (chosenS <= curS + 1.0E-4) {
                chosenS = Math.min(totalLength, curS + MIN_ADAPTIVE_STEP);
            }
            PlannedNode nextNode = sampleNode(poly, chosenS, sign, lateralOffset);
            if (!nextNode.blockPos().equals(curNode.blockPos()) || chosenS >= totalLength - 1.0E-4) {
                nodes.add(nextNode);
                curNode = nextNode;
            }
            curS = chosenS;
        }

        return deduplicateAdjacent(nodes);
    }

    public static List<PlannedRun> planWithGaps(
            List<TrackPoint> centerline,
            int sideSign,
            double lateralOffset,
            double maxSpanLength,
            double maxChordError,
            List<PlacementPolicy.GapInterval> gaps
    ) {
        Polyline poly = Polyline.of(centerline);
        double totalLength = poly.length();
        if (poly.points.length == 0 || totalLength < 0.25) {
            return List.of();
        }
        if (gaps == null || gaps.isEmpty()) {
            List<PlannedNode> nodes = planContinuousRun(centerline, sideSign, lateralOffset, maxSpanLength, maxChordError);
            return nodes.isEmpty() ? List.of() : List.of(new PlannedRun(nodes));
        }

        List<PlacementPolicy.GapInterval> merged = mergeGaps(gaps, totalLength);
        List<PlannedRun> runs = new ArrayList<>();
        double cursor = 0.0;

        for (PlacementPolicy.GapInterval gap : merged) {
            if (gap.startS() - cursor >= 0.5) {
                List<TrackPoint> sub = poly.subPolyline(cursor, gap.startS());
                List<PlannedNode> subNodes = planContinuousRun(sub, sideSign, lateralOffset, maxSpanLength, maxChordError);
                if (!subNodes.isEmpty()) {
                    runs.add(new PlannedRun(shiftArcS(subNodes, cursor)));
                }
            }
            cursor = Math.max(cursor, gap.endS());
        }

        if (totalLength - cursor >= 0.5) {
            List<TrackPoint> sub = poly.subPolyline(cursor, totalLength);
            List<PlannedNode> subNodes = planContinuousRun(sub, sideSign, lateralOffset, maxSpanLength, maxChordError);
            if (!subNodes.isEmpty()) {
                runs.add(new PlannedRun(shiftArcS(subNodes, cursor)));
            }
        }

        return runs;
    }

    private static List<PlannedNode> shiftArcS(List<PlannedNode> nodes, double offsetS) {
        if (offsetS == 0.0) {
            return nodes;
        }
        List<PlannedNode> out = new ArrayList<>(nodes.size());
        for (PlannedNode n : nodes) {
            out.add(new PlannedNode(n.arcS() + offsetS, n.blockPos(), n.idealPos(), n.sideSign()));
        }
        return out;
    }

    private static List<PlacementPolicy.GapInterval> mergeGaps(List<PlacementPolicy.GapInterval> gaps, double totalLength) {
        List<PlacementPolicy.GapInterval> clamped = new ArrayList<>();
        for (PlacementPolicy.GapInterval g : gaps) {
            double lo = Math.max(0.0, Math.min(totalLength, g.startS()));
            double hi = Math.max(0.0, Math.min(totalLength, g.endS()));
            if (hi > lo + 1.0E-4) {
                clamped.add(new PlacementPolicy.GapInterval(lo, hi));
            }
        }
        clamped.sort(Comparator.comparingDouble(PlacementPolicy.GapInterval::startS));
        List<PlacementPolicy.GapInterval> merged = new ArrayList<>();
        for (PlacementPolicy.GapInterval g : clamped) {
            if (merged.isEmpty()) {
                merged.add(g);
            } else {
                PlacementPolicy.GapInterval last = merged.getLast();
                if (g.startS() <= last.endS() + 1.0E-4) {
                    merged.set(merged.size() - 1, new PlacementPolicy.GapInterval(last.startS(), Math.max(last.endS(), g.endS())));
                } else {
                    merged.add(g);
                }
            }
        }
        return merged;
    }

    private static List<PlannedNode> tryUniformPlan(
            Polyline poly,
            double s0,
            double s1,
            int nSpans,
            int sign,
            double lateralOffset,
            double maxSpan,
            double maxChordError
    ) {
        List<PlannedNode> out = new ArrayList<>(nSpans + 1);
        for (int k = 0; k <= nSpans; k++) {
            double s = k == nSpans ? s1 : s0 + (s1 - s0) * k / nSpans;
            out.add(sampleNode(poly, s, sign, lateralOffset));
        }
        for (int i = 1; i < out.size(); i++) {
            if (!spanFits(poly, out.get(i - 1), out.get(i), sign, lateralOffset, maxSpan, maxChordError)) {
                return null;
            }
        }
        return out;
    }

    private static double chooseNextS(
            Polyline poly,
            double startS,
            double maxS,
            PlannedNode startNode,
            int sign,
            double lateralOffset,
            double maxSpan,
            double maxChordError
    ) {
        PlannedNode endCand = sampleNode(poly, maxS, sign, lateralOffset);
        if (spanFits(poly, startNode, endCand, sign, lateralOffset, maxSpan, maxChordError)) {
            return maxS;
        }
        double lo = Math.min(maxS, startS + MIN_ADAPTIVE_STEP);
        double hi = maxS;
        double best = lo;
        for (int iter = 0; iter < 10; iter++) {
            double mid = 0.5 * (lo + hi);
            PlannedNode midNode = sampleNode(poly, mid, sign, lateralOffset);
            if (spanFits(poly, startNode, midNode, sign, lateralOffset, maxSpan, maxChordError)) {
                best = mid;
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return best;
    }

    private static boolean spanFits(
            Polyline poly,
            PlannedNode a,
            PlannedNode b,
            int sign,
            double lateralOffset,
            double maxSpan,
            double maxChordError
    ) {
        double discreteDist = a.blockPos().centerDistanceTo(b.blockPos());
        if (discreteDist > maxSpan + 0.5) {
            return false;
        }
        if (Math.abs(b.blockPos().y() - a.blockPos().y()) > 2) {
            return false;
        }
        TrackPoint segA = a.idealPos();
        TrackPoint segB = b.idealPos();
        TrackPoint blkA = a.blockPos().center();
        TrackPoint blkB = b.blockPos().center();

        double ds = b.arcS() - a.arcS();
        if (ds <= 0.5) {
            return true;
        }
        int checks = Math.max(2, (int) Math.ceil(ds / 0.5));
        for (int k = 1; k < checks; k++) {
            double frac = (double) k / checks;
            double s = a.arcS() + ds * frac;
            PlannedNode mid = sampleNode(poly, s, sign, lateralOffset);
            TrackPoint ideal = mid.idealPos();

            // Check ideal chord sagitta (smooth curve accuracy)
            TrackPoint idealProj = closestPointOnSegment(segA, segB, ideal);
            double horizSagitta = ideal.horizontalDistanceTo(idealProj);
            double vertSagitta = Math.abs(ideal.y() - idealProj.y());
            if (horizSagitta > maxChordError || vertSagitta > DEFAULT_MAX_VERTICAL_ERROR) {
                return false;
            }

            // Also verify actual block-center wire segment stays within rail_contact_shoe tolerance
            // (sidewaysReach = 0.5, vertical half-reach = 0.5 -> allow 0.45 with block quantization)
            TrackPoint blkProj = closestPointOnSegment(blkA, blkB, ideal);
            double horizBlk = ideal.horizontalDistanceTo(blkProj);
            double vertBlk = Math.abs(ideal.y() - blkProj.y());
            if (horizBlk > 0.48 || vertBlk > 0.48) {
                if (ds > 2.0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static TrackPoint closestPointOnSegment(TrackPoint a, TrackPoint b, TrackPoint p) {
        TrackPoint ab = b.subtract(a);
        double denom = ab.lengthSquared();
        if (denom < 1.0E-9) {
            return a;
        }
        TrackPoint ap = p.subtract(a);
        double t = (ap.x() * ab.x() + ap.y() * ab.y() + ap.z() * ab.z()) / denom;
        t = Math.max(0.0, Math.min(1.0, t));
        return a.lerp(b, t);
    }

    private static PlannedNode sampleNode(Polyline poly, double s, int sign, double lateralOffset) {
        TrackPoint center = poly.at(s);
        TrackPoint right = poly.tangent(s).horizontalRightNormal();
        double ox = center.x() + right.x() * sign * lateralOffset;
        double oz = center.z() + right.z() * sign * lateralOffset;
        int trackY = (int) Math.floor(center.y() - 0.1875 + 0.01);
        double idealY = center.y() - 0.1875 + 0.5;
        GridPos blockPos = new GridPos((int) Math.floor(ox), trackY, (int) Math.floor(oz));
        return new PlannedNode(s, blockPos, new TrackPoint(ox, idealY, oz), sign);
    }

    private static List<PlannedNode> deduplicateAdjacent(List<PlannedNode> nodes) {
        List<PlannedNode> out = new ArrayList<>(nodes.size());
        for (PlannedNode node : nodes) {
            if (out.isEmpty() || !out.getLast().blockPos().equals(node.blockPos())) {
                out.add(node);
            }
        }
        return out;
    }

    private static final class Polyline {
        final TrackPoint[] points;
        final double[] arc;

        private Polyline(TrackPoint[] points, double[] arc) {
            this.points = points;
            this.arc = arc;
        }

        static Polyline of(List<TrackPoint> raw) {
            if (raw == null || raw.isEmpty()) {
                return new Polyline(new TrackPoint[0], new double[0]);
            }
            List<TrackPoint> dedup = new ArrayList<>(raw.size());
            for (TrackPoint p : raw) {
                if (dedup.isEmpty() || dedup.getLast().subtract(p).lengthSquared() > 1.0E-8) {
                    dedup.add(p);
                }
            }
            TrackPoint[] pts = dedup.toArray(new TrackPoint[0]);
            double[] arc = new double[pts.length];
            for (int i = 1; i < pts.length; i++) {
                arc[i] = arc[i - 1] + pts[i - 1].distanceTo(pts[i]);
            }
            return new Polyline(pts, arc);
        }

        double length() {
            return arc.length == 0 ? 0.0 : arc[arc.length - 1];
        }

        TrackPoint at(double s) {
            if (points.length == 1) {
                return points[0];
            }
            double clamped = Math.max(0.0, Math.min(length(), s));
            int lo = 0;
            int hi = arc.length - 1;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (arc[mid] <= clamped) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            double span = arc[hi] - arc[lo];
            double f = span < 1.0E-9 ? 0.0 : (clamped - arc[lo]) / span;
            return points[lo].lerp(points[hi], f);
        }

        TrackPoint tangent(double s) {
            double len = length();
            double a = Math.max(0.0, s - 0.5);
            double b = Math.min(len, s + 0.5);
            TrackPoint d = at(b).subtract(at(a));
            if (d.horizontalLength() < 1.0E-6) {
                d = at(len).subtract(at(0.0));
            }
            return d.normalizeHorizontal();
        }

        List<TrackPoint> subPolyline(double s0, double s1) {
            List<TrackPoint> out = new ArrayList<>();
            out.add(at(s0));
            for (int i = 0; i < points.length; i++) {
                if (arc[i] > s0 + 1.0E-5 && arc[i] < s1 - 1.0E-5) {
                    out.add(points[i]);
                }
            }
            out.add(at(s1));
            return out;
        }
    }
}
