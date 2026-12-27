package net.irthirdrail.geometry;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThirdRailSpanPlannerTest {

    @Test
    void straightTrackRespectsOffsetAndMaxSpanLength() {
        List<TrackPoint> straight = List.of(
                new TrackPoint(0.5, 64.1875, 0.5),
                new TrackPoint(30.5, 64.1875, 0.5)
        );

        var nodes = ThirdRailSpanPlanner.planContinuousRun(
                straight, 1, ThirdRailSpanPlanner.DEFAULT_LATERAL_OFFSET,
                ThirdRailSpanPlanner.DEFAULT_MAX_SPAN_LENGTH, ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR);

        assertTrue(nodes.size() >= 6, "30m straight with <=7m max span needs at least 6 nodes");
        for (var node : nodes) {
            assertEquals(64, node.blockPos().y());
            assertEquals(2, node.blockPos().z(), "Eastbound +1 (right/south) with 2.0 offset from z=0.5 lands at z=2");
        }
        for (int i = 1; i < nodes.size(); i++) {
            double dist = nodes.get(i - 1).blockPos().centerDistanceTo(nodes.get(i).blockPos());
            assertTrue(dist <= 7.5, "Discrete block-center span must stay strictly within CEE 8m bus wire limit, got " + dist);
        }
    }

    @Test
    void diagonalTrackRespectsOffsetAndMaxSpanLength() {
        List<TrackPoint> diag = List.of(
                new TrackPoint(0.5, 70.1875, 0.5),
                new TrackPoint(20.5, 70.1875, 20.5)
        );

        var nodes = ThirdRailSpanPlanner.planContinuousRun(
                diag, 1, ThirdRailSpanPlanner.DEFAULT_LATERAL_OFFSET,
                ThirdRailSpanPlanner.DEFAULT_MAX_SPAN_LENGTH, ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR);

        assertTrue(nodes.size() >= 5);
        for (int i = 1; i < nodes.size(); i++) {
            double dist = nodes.get(i - 1).blockPos().centerDistanceTo(nodes.get(i).blockPos());
            assertTrue(dist <= 7.5, "Diagonal discrete span exceeded safe limit: " + dist);
        }
    }

    @Test
    void curvedTrackShortensSpansToKeepChordErrorWithinContactShoeTolerance() {
        // 90-degree circular arc of radius 14 blocks (tight Create curve)
        double radius = 14.0;
        List<TrackPoint> curve = new ArrayList<>();
        int steps = 60;
        for (int i = 0; i <= steps; i++) {
            double theta = (Math.PI / 2.0) * i / steps;
            curve.add(new TrackPoint(radius * Math.sin(theta) + 0.5, 64.1875, radius * (1.0 - Math.cos(theta)) + 0.5));
        }

        var nodes = ThirdRailSpanPlanner.planContinuousRun(
                curve, 1, ThirdRailSpanPlanner.DEFAULT_LATERAL_OFFSET,
                ThirdRailSpanPlanner.DEFAULT_MAX_SPAN_LENGTH, ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR);

        assertTrue(nodes.size() >= 5, "Tight curve should insert extra nodes to bound sagitta");
        for (int i = 1; i < nodes.size(); i++) {
            var a = nodes.get(i - 1);
            var b = nodes.get(i);
            assertTrue(a.blockPos().centerDistanceTo(b.blockPos()) <= 7.5);
            // Midpoint sagitta check against ideal offset curve
            TrackPoint chordMid = a.idealPos().lerp(b.idealPos(), 0.5);
            double midS = 0.5 * (a.arcS() + b.arcS());
            // Ensure chord midpoint does not deviate excessively from ideal arc
            double arcR = radius - 2.0; // inner side for +1 right normal on curving south-east arc
            double expectedDistFromCenter = Math.hypot(chordMid.x() - 0.5, chordMid.z() - (radius + 0.5));
            assertTrue(Math.abs(expectedDistFromCenter - arcR) <= ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR + 0.08,
                    "Curve chord sagitta exceeded tolerance: " + Math.abs(expectedDistFromCenter - arcR) + " at s=" + midS);
        }
    }

    @Test
    void slopedTrackFollowsElevationWithinVerticalTolerance() {
        // 24-block ramp rising 4 blocks (1:6 slope)
        List<TrackPoint> slope = new ArrayList<>();
        for (int i = 0; i <= 24; i++) {
            slope.add(new TrackPoint(i + 0.5, 64.1875 + (4.0 * i / 24.0), 0.5));
        }

        var nodes = ThirdRailSpanPlanner.planContinuousRun(
                slope, 1, ThirdRailSpanPlanner.DEFAULT_LATERAL_OFFSET,
                ThirdRailSpanPlanner.DEFAULT_MAX_SPAN_LENGTH, ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR);

        assertEquals(64, nodes.getFirst().blockPos().y());
        assertEquals(68, nodes.getLast().blockPos().y());
        for (int i = 1; i < nodes.size(); i++) {
            assertTrue(nodes.get(i - 1).blockPos().centerDistanceTo(nodes.get(i).blockPos()) <= 7.5);
            assertTrue(Math.abs(nodes.get(i).blockPos().y() - nodes.get(i - 1).blockPos().y()) <= 2);
        }
    }

    @Test
    void planWithGapsSplitsIntoSeparateRunsAroundJunction() {
        List<TrackPoint> straight = List.of(
                new TrackPoint(0.5, 64.1875, 0.5),
                new TrackPoint(40.5, 64.1875, 0.5)
        );
        var runs = ThirdRailSpanPlanner.planWithGaps(
                straight, 1, 2.0, 7.0, 0.35,
                List.of(new PlacementPolicy.GapInterval(14.0, 26.0))
        );

        assertEquals(2, runs.size());
        assertTrue(runs.get(0).nodes().getLast().arcS() <= 14.0 + 1.0E-6);
        assertTrue(runs.get(1).nodes().getFirst().arcS() >= 26.0 - 1.0E-6);
    }
}
