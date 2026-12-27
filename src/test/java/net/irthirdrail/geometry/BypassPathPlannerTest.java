package net.irthirdrail.geometry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BypassPathPlannerTest {

    @Test
    void shortGapUsesDropUndergroundAndRise() {
        GridPos from = new GridPos(10, 64, 2);
        GridPos to = new GridPos(20, 64, 2);

        var path = BypassPathPlanner.planBypass(from, to, -2, BypassPathPlanner.DEFAULT_MAX_BYPASS_SPAN);
        assertEquals(from, path.getFirst());
        assertEquals(to, path.getLast());
        assertTrue(path.size() >= 4, "Should route from -> underFrom -> underTo -> to");
        assertEquals(62, path.get(1).y());
        assertEquals(62, path.get(path.size() - 2).y());
        for (int i = 1; i < path.size(); i++) {
            assertTrue(path.get(i - 1).centerDistanceTo(path.get(i)) <= BypassPathPlanner.DEFAULT_MAX_BYPASS_SPAN);
        }
    }

    @Test
    void longGapSubdividesIntermediateRelayNodesWithinMaxWireSpan() {
        GridPos from = new GridPos(0, 70, 2);
        GridPos to = new GridPos(60, 70, -2);

        var path = BypassPathPlanner.planBypass(from, to, -3, 20.0);
        assertEquals(from, path.getFirst());
        assertEquals(to, path.getLast());
        assertTrue(path.size() >= 6, "60m gap with 20m max span requires intermediate underground relays");
        for (int i = 1; i < path.size(); i++) {
            double dist = path.get(i - 1).centerDistanceTo(path.get(i));
            assertTrue(dist <= 20.0 + 1.0E-6, "Bypass hop exceeded max wire span: " + dist);
        }
    }
}
