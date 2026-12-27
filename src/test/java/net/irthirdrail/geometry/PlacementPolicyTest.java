package net.irthirdrail.geometry;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlacementPolicyTest {

    @Test
    void independentOverheadAndThirdRailCombinations() {
        var dual = PlacementPolicy.resolveElectrification(PlacementPolicy.LineKind.MAIN, true, true, false, false);
        assertTrue(dual.overhead());
        assertTrue(dual.thirdRail());

        var thirdOnly = PlacementPolicy.resolveElectrification(PlacementPolicy.LineKind.MAIN, false, true, true, false);
        assertFalse(thirdOnly.overhead());
        assertTrue(thirdOnly.thirdRail());

        var branchOverheadOnly = PlacementPolicy.resolveElectrification(PlacementPolicy.LineKind.BRANCH, false, true, true, false);
        assertTrue(branchOverheadOnly.overhead());
        assertFalse(branchOverheadOnly.thirdRail());

        var none = PlacementPolicy.resolveElectrification(PlacementPolicy.LineKind.BRANCH, true, true, false, false);
        assertFalse(none.overhead());
        assertFalse(none.thirdRail());
    }

    @Test
    void singleAndDualTrackSideSelection() {
        assertEquals(1, PlacementPolicy.resolveTrackSide(false, 0, PlacementPolicy.SingleTrackSide.RIGHT, PlacementPolicy.DualTrackPlacement.OUTER));
        assertEquals(-1, PlacementPolicy.resolveTrackSide(false, 0, PlacementPolicy.SingleTrackSide.LEFT, PlacementPolicy.DualTrackPlacement.OUTER));

        // Dual track: outer sign +1 -> OUTER=+1, INNER=-1
        assertEquals(1, PlacementPolicy.resolveTrackSide(true, 1, PlacementPolicy.SingleTrackSide.LEFT, PlacementPolicy.DualTrackPlacement.OUTER));
        assertEquals(-1, PlacementPolicy.resolveTrackSide(true, 1, PlacementPolicy.SingleTrackSide.LEFT, PlacementPolicy.DualTrackPlacement.INNER));

        // Dual track: outer sign -1 -> OUTER=-1, INNER=+1
        assertEquals(-1, PlacementPolicy.resolveTrackSide(true, -1, PlacementPolicy.SingleTrackSide.RIGHT, PlacementPolicy.DualTrackPlacement.OUTER));
        assertEquals(1, PlacementPolicy.resolveTrackSide(true, -1, PlacementPolicy.SingleTrackSide.RIGHT, PlacementPolicy.DualTrackPlacement.INNER));
    }

    @Test
    void stationSideOverrideAvoidsSinglePlatformAndStaysContinuousOnDualPlatforms() {
        // Platform on right -> switch to left (-1)
        var pRight = PlacementPolicy.resolveStationSide(false, true, 1, true);
        assertEquals(-1, pRight.sideSign());
        assertFalse(pRight.underPlatformClearance());

        // Platform on left -> switch to right (+1)
        var pLeft = PlacementPolicy.resolveStationSide(true, false, -1, true);
        assertEquals(1, pLeft.sideSign());
        assertFalse(pLeft.underPlatformClearance());

        // Platforms on BOTH sides -> never cut power; keep default side with under-platform clearance flag
        var pBoth = PlacementPolicy.resolveStationSide(true, true, 1, true);
        assertEquals(1, pBoth.sideSign());
        assertTrue(pBoth.underPlatformClearance());

        // Override disabled -> keep default side
        var noOverride = PlacementPolicy.resolveStationSide(false, true, 1, false);
        assertEquals(1, noOverride.sideSign());
        assertFalse(noOverride.underPlatformClearance());
    }

    @Test
    void gapIntervalContainment() {
        var gaps = List.of(new PlacementPolicy.GapInterval(10.0, 22.0), new PlacementPolicy.GapInterval(40.0, 48.0));
        assertFalse(PlacementPolicy.isInAnyGap(9.5, gaps));
        assertTrue(PlacementPolicy.isInAnyGap(10.0, gaps));
        assertTrue(PlacementPolicy.isInAnyGap(16.0, gaps));
        assertFalse(PlacementPolicy.isInAnyGap(30.0, gaps));
        assertTrue(PlacementPolicy.isInAnyGap(44.0, gaps));
    }
}
