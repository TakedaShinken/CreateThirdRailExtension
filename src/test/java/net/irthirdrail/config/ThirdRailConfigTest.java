package net.irthirdrail.config;

import net.irthirdrail.compat.ThirdRailResistanceHelper;
import net.irthirdrail.geometry.PlacementPolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThirdRailConfigTest {

    @Test
    void defaultSettingsAreValidAndConsistent() {
        var mainRule = PlacementPolicy.resolveElectrification(
                PlacementPolicy.LineKind.MAIN,
                ThirdRailConfigDefaults.MAIN_LINE_OVERHEAD,
                ThirdRailConfigDefaults.MAIN_LINE_THIRD_RAIL,
                ThirdRailConfigDefaults.BRANCH_LINE_OVERHEAD,
                ThirdRailConfigDefaults.BRANCH_LINE_THIRD_RAIL
        );
        assertFalse(mainRule.overhead());
        assertTrue(mainRule.thirdRail());

        var branchRule = PlacementPolicy.resolveElectrification(
                PlacementPolicy.LineKind.BRANCH,
                ThirdRailConfigDefaults.MAIN_LINE_OVERHEAD,
                ThirdRailConfigDefaults.MAIN_LINE_THIRD_RAIL,
                ThirdRailConfigDefaults.BRANCH_LINE_OVERHEAD,
                ThirdRailConfigDefaults.BRANCH_LINE_THIRD_RAIL
        );
        assertTrue(branchRule.overhead());
        assertFalse(branchRule.thirdRail());

        assertTrue(ThirdRailConfigDefaults.STATION_THIRD_RAIL);
        assertTrue(ThirdRailConfigDefaults.STATION_SIDE_OVERRIDE);
        assertTrue(ThirdRailConfigDefaults.SKIP_JUNCTIONS);
        assertTrue(ThirdRailConfigDefaults.BRIDGE_GAPS_WITH_UNDERGROUND_CABLE);

        assertTrue(ThirdRailConfigDefaults.CUSTOM_RESISTANCE_MULTIPLIER >= ThirdRailConfigDefaults.MIN_RESISTANCE_MULTIPLIER);
        assertTrue(ThirdRailConfigDefaults.CUSTOM_RESISTANCE_MULTIPLIER <= ThirdRailConfigDefaults.MAX_RESISTANCE_MULTIPLIER);
        assertTrue(ThirdRailConfigDefaults.FEEDER_TAP_INTERVAL >= ThirdRailConfigDefaults.MIN_FEEDER_TAP_INTERVAL);
        assertTrue(ThirdRailConfigDefaults.FEEDER_TAP_INTERVAL <= ThirdRailConfigDefaults.MAX_FEEDER_TAP_INTERVAL);

        double mitigated = ThirdRailResistanceHelper.effectiveResistance(
                0.003,
                ThirdRailConfigDefaults.RESISTANCE_MITIGATION_MODE,
                ThirdRailConfigDefaults.CUSTOM_RESISTANCE_MULTIPLIER
        );
        assertEquals(0.00075, mitigated, 1.0E-9);
    }
}
