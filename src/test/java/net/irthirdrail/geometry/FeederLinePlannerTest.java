package net.irthirdrail.geometry;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FeederLinePlannerTest {

    @Test
    void createsParallelFeederAndPeriodicTaps() {
        List<GridPos> railNodes = new ArrayList<>();
        for (int x = 0; x <= 60; x += 6) {
            railNodes.add(new GridPos(x, 64, 2));
        }

        var plan = FeederLinePlanner.planFeeder(railNodes, -2, 24, 24.0);
        assertFalse(plan.feederNodes().isEmpty());
        assertFalse(plan.feederSpans().isEmpty());
        assertTrue(plan.tapSpans().size() >= 3, "60m run with 24m tap interval should tap start, middle(s), and end");
        for (var node : plan.feederNodes()) {
            assertEquals(62, node.y());
        }
        for (var edge : plan.feederSpans()) {
            assertTrue(edge.a().centerDistanceTo(edge.b()) <= 24.0 + 1.0E-6);
        }
    }
}
