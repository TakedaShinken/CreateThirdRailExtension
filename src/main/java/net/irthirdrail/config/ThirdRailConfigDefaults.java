package net.irthirdrail.config;

import net.irthirdrail.compat.ThirdRailResistanceHelper;
import net.irthirdrail.geometry.PlacementPolicy;

/**
 * Pure-Java default values and bounds for {@link ThirdRailConfig}, testable without NeoForge bootstrap.
 */
public final class ThirdRailConfigDefaults {
    public static final boolean MAIN_LINE_OVERHEAD = false;
    public static final boolean MAIN_LINE_THIRD_RAIL = true;
    public static final boolean BRANCH_LINE_OVERHEAD = true;
    public static final boolean BRANCH_LINE_THIRD_RAIL = false;

    public static final PlacementPolicy.SingleTrackSide SINGLE_TRACK_SIDE = PlacementPolicy.SingleTrackSide.RIGHT;
    public static final PlacementPolicy.DualTrackPlacement DUAL_TRACK_PLACEMENT = PlacementPolicy.DualTrackPlacement.OUTER;
    public static final boolean STATION_THIRD_RAIL = true;
    public static final boolean STATION_SIDE_OVERRIDE = true;

    public static final boolean SKIP_JUNCTIONS = true;
    public static final boolean BRIDGE_GAPS_WITH_UNDERGROUND_CABLE = true;

    public static final ThirdRailResistanceHelper.MitigationMode RESISTANCE_MITIGATION_MODE =
            ThirdRailResistanceHelper.MitigationMode.REDUCED;
    public static final double CUSTOM_RESISTANCE_MULTIPLIER = 0.25;
    public static final double MIN_RESISTANCE_MULTIPLIER = 0.01;
    public static final double MAX_RESISTANCE_MULTIPLIER = 1.0;

    public static final double MAX_TEMPERATURE_MULTIPLIER = 1.0;
    public static final double MIN_TEMPERATURE_MULTIPLIER = 1.0;
    public static final double MAX_TEMPERATURE_MULTIPLIER_LIMIT = 10.0;

    public static final boolean ENABLE_PARALLEL_FEEDER = false;
    public static final int FEEDER_TAP_INTERVAL = 32;
    public static final int MIN_FEEDER_TAP_INTERVAL = 12;
    public static final int MAX_FEEDER_TAP_INTERVAL = 128;

    private ThirdRailConfigDefaults() {
    }
}
