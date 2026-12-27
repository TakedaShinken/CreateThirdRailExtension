package net.irthirdrail.compat;

/**
 * Pure-Java electrical resistance and thermal mitigation calculator for CEE third-rail spans.
 */
public final class ThirdRailResistanceHelper {
    public static final double MIN_SAFE_RESISTANCE = 1.0E-4;

    public enum MitigationMode {
        VANILLA,
        REDUCED,
        LOSSLESS
    }

    private ThirdRailResistanceHelper() {
    }

    public static double effectiveResistance(double vanillaResistance, MitigationMode mode, double customMultiplier) {
        double base = Math.max(MIN_SAFE_RESISTANCE, vanillaResistance);
        if (mode == null || mode == MitigationMode.VANILLA) {
            return base;
        }
        if (mode == MitigationMode.LOSSLESS) {
            return MIN_SAFE_RESISTANCE;
        }
        double factor = Math.max(0.0, customMultiplier);
        return Math.max(MIN_SAFE_RESISTANCE, base * factor);
    }

    public static double effectiveMaxTemperature(double vanillaMaxTemp, double multiplier) {
        double factor = Math.max(1.0, multiplier);
        return vanillaMaxTemp * factor;
    }

    public static double parallelEffectiveResistance(double railOhmsPerMeter, double feederOhmsPerMeter) {
        if (railOhmsPerMeter <= 0.0 || feederOhmsPerMeter <= 0.0) {
            return Math.max(MIN_SAFE_RESISTANCE, Math.min(railOhmsPerMeter, feederOhmsPerMeter));
        }
        return (railOhmsPerMeter * feederOhmsPerMeter) / (railOhmsPerMeter + feederOhmsPerMeter);
    }
}
