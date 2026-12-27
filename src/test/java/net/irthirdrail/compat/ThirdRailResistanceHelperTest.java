package net.irthirdrail.compat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThirdRailResistanceHelperTest {

    @Test
    void mitigationModesAdjustResistanceSafely() {
        double vanilla = 0.003;
        assertEquals(0.003, ThirdRailResistanceHelper.effectiveResistance(vanilla, ThirdRailResistanceHelper.MitigationMode.VANILLA, 0.25), 1.0E-9);
        assertEquals(0.00075, ThirdRailResistanceHelper.effectiveResistance(vanilla, ThirdRailResistanceHelper.MitigationMode.REDUCED, 0.25), 1.0E-9);
        assertEquals(ThirdRailResistanceHelper.MIN_SAFE_RESISTANCE,
                ThirdRailResistanceHelper.effectiveResistance(vanilla, ThirdRailResistanceHelper.MitigationMode.LOSSLESS, 0.25), 1.0E-9);
        // Never drops below solver-safe minimum
        assertTrue(ThirdRailResistanceHelper.effectiveResistance(vanilla, ThirdRailResistanceHelper.MitigationMode.REDUCED, 0.0)
                >= ThirdRailResistanceHelper.MIN_SAFE_RESISTANCE);
    }

    @Test
    void maxTemperatureMultiplierClampsToAtLeastOne() {
        assertEquals(15000.0, ThirdRailResistanceHelper.effectiveMaxTemperature(15000.0, 1.0), 1.0E-6);
        assertEquals(30000.0, ThirdRailResistanceHelper.effectiveMaxTemperature(15000.0, 2.0), 1.0E-6);
        assertEquals(15000.0, ThirdRailResistanceHelper.effectiveMaxTemperature(15000.0, 0.5), 1.0E-6);
    }

    @Test
    void parallelFeederReducesEffectiveResistance() {
        double parallel = ThirdRailResistanceHelper.parallelEffectiveResistance(0.003, 0.005);
        assertEquals(0.001875, parallel, 1.0E-9);
        assertTrue(parallel < 0.003);
    }
}
