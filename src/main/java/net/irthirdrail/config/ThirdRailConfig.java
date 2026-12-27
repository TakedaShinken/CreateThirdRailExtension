package net.irthirdrail.config;

import net.irthirdrail.compat.ThirdRailResistanceHelper;
import net.irthirdrail.geometry.PlacementPolicy;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Common configuration ({@code infiniterailways_thirdrail-common.toml}).
 * Supports fully independent overhead vs third-rail electrification per line tier,
 * dual electrification coexistence, station continuous third rail, gap bypasses,
 * and electrical resistance mitigation.
 */
public final class ThirdRailConfig {
    public static final ModConfigSpec COMMON_SPEC;
    public static final Common COMMON;

    static {
        Pair<Common, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(Common::new);
        COMMON = pair.getLeft();
        COMMON_SPEC = pair.getRight();
    }

    private ThirdRailConfig() {
    }

    public static final class Common {
        // [electrification]
        public final ModConfigSpec.BooleanValue mainLineOverhead;
        public final ModConfigSpec.BooleanValue mainLineThirdRail;
        public final ModConfigSpec.BooleanValue branchLineOverhead;
        public final ModConfigSpec.BooleanValue branchLineThirdRail;

        // [placement]
        public final ModConfigSpec.EnumValue<PlacementPolicy.SingleTrackSide> singleTrackSide;
        public final ModConfigSpec.EnumValue<PlacementPolicy.DualTrackPlacement> dualTrackPlacement;
        public final ModConfigSpec.BooleanValue stationThirdRail;
        public final ModConfigSpec.BooleanValue stationSideOverride;

        // [gaps]
        public final ModConfigSpec.BooleanValue skipJunctions;
        public final ModConfigSpec.BooleanValue bridgeGapsWithUndergroundCable;

        // [electrical_mitigation]
        public final ModConfigSpec.EnumValue<ThirdRailResistanceHelper.MitigationMode> resistanceMitigationMode;
        public final ModConfigSpec.DoubleValue customResistanceMultiplier;
        public final ModConfigSpec.DoubleValue maxTemperatureMultiplier;
        public final ModConfigSpec.BooleanValue enableParallelFeeder;
        public final ModConfigSpec.IntValue feederTapInterval;

        Common(ModConfigSpec.Builder builder) {
            builder.comment(
                    "Independent electrification settings for main lines and branch lines.",
                    "Overhead wires and third rail can be toggled independently, including dual electrification (both true)."
            ).push("electrification");

            mainLineOverhead = builder
                    .comment("Generate overhead catenary (masts + wires) on main lines.")
                    .define("mainLineOverhead", ThirdRailConfigDefaults.MAIN_LINE_OVERHEAD);

            mainLineThirdRail = builder
                    .comment("Generate Create: Electro Energetics third rail along main lines.")
                    .define("mainLineThirdRail", ThirdRailConfigDefaults.MAIN_LINE_THIRD_RAIL);

            branchLineOverhead = builder
                    .comment("Generate overhead catenary (masts + wires) on branch lines.")
                    .define("branchLineOverhead", ThirdRailConfigDefaults.BRANCH_LINE_OVERHEAD);

            branchLineThirdRail = builder
                    .comment("Generate Create: Electro Energetics third rail along branch lines.")
                    .define("branchLineThirdRail", ThirdRailConfigDefaults.BRANCH_LINE_THIRD_RAIL);

            builder.pop();

            builder.comment("Trackside and station third-rail placement geometry.").push("placement");

            singleTrackSide = builder
                    .comment("Default side for third-rail placement on single-track lines (relative to travel direction).")
                    .defineEnum("singleTrackSide", ThirdRailConfigDefaults.SINGLE_TRACK_SIDE);

            dualTrackPlacement = builder
                    .comment("Placement side on dual-track lines: OUTER (outside the pair) or INNER (between tracks).")
                    .defineEnum("dualTrackPlacement", ThirdRailConfigDefaults.DUAL_TRACK_PLACEMENT);

            stationThirdRail = builder
                    .comment("Continuously lay third rail through stations so stopped trains always keep power.")
                    .define("stationThirdRail", ThirdRailConfigDefaults.STATION_THIRD_RAIL);

            stationSideOverride = builder
                    .comment("Automatically place station third rail on the side opposite to the platform when possible.")
                    .define("stationSideOverride", ThirdRailConfigDefaults.STATION_SIDE_OVERRIDE);

            builder.pop();

            builder.comment("Junction/crossover gap handling and insulated electrical bypass.").push("gaps");

            skipJunctions = builder
                    .comment("Interrupt third-rail spans across switches, crossovers, and track crossings.")
                    .define("skipJunctions", ThirdRailConfigDefaults.SKIP_JUNCTIONS);

            bridgeGapsWithUndergroundCable = builder
                    .comment("Electrically bridge interrupted sections (junctions, crossovers, station side switches) with heavily insulated underground or under-bridge cables.")
                    .define("bridgeGapsWithUndergroundCable", ThirdRailConfigDefaults.BRIDGE_GAPS_WITH_UNDERGROUND_CABLE);

            builder.pop();

            builder.comment(
                    "Electrical resistance and long-distance voltage drop mitigation for third-rail lines.",
                    "CEE iron_rail has 0.003 Ohms/m resistance by default (vs 0.005 Ohms/m for copper catenary)."
            ).push("electrical_mitigation");

            resistanceMitigationMode = builder
                    .comment(
                            "VANILLA: use CEE's default ironRailResistance (0.003 Ohms/m).",
                            "REDUCED: multiply iron_rail resistance by customResistanceMultiplier for longer substation spacing.",
                            "LOSSLESS: clamp iron_rail resistance to solver-safe minimum (0.0001 Ohms/m)."
                    )
                    .defineEnum("resistanceMitigationMode", ThirdRailConfigDefaults.RESISTANCE_MITIGATION_MODE);

            customResistanceMultiplier = builder
                    .comment("Resistance multiplier applied when resistanceMitigationMode is REDUCED (0.01 = 100x longer range, 1.0 = vanilla).")
                    .defineInRange("customResistanceMultiplier", ThirdRailConfigDefaults.CUSTOM_RESISTANCE_MULTIPLIER,
                            ThirdRailConfigDefaults.MIN_RESISTANCE_MULTIPLIER, ThirdRailConfigDefaults.MAX_RESISTANCE_MULTIPLIER);

            maxTemperatureMultiplier = builder
                    .comment("Thermal/current limit multiplier for iron_rail (1.0 = vanilla CEE 15000 maxTemp).")
                    .defineInRange("maxTemperatureMultiplier", ThirdRailConfigDefaults.MAX_TEMPERATURE_MULTIPLIER,
                            ThirdRailConfigDefaults.MIN_TEMPERATURE_MULTIPLIER, ThirdRailConfigDefaults.MAX_TEMPERATURE_MULTIPLIER_LIMIT);

            enableParallelFeeder = builder
                    .comment("Physically lay a parallel underground/under-bridge heavily insulated feeder cable tapped into the third rail periodically (reduces effective resistance even in VANILLA mode).")
                    .define("enableParallelFeeder", ThirdRailConfigDefaults.ENABLE_PARALLEL_FEEDER);

            feederTapInterval = builder
                    .comment("Distance in blocks between parallel feeder tap connections into the third rail.")
                    .defineInRange("feederTapInterval", ThirdRailConfigDefaults.FEEDER_TAP_INTERVAL,
                            ThirdRailConfigDefaults.MIN_FEEDER_TAP_INTERVAL, ThirdRailConfigDefaults.MAX_FEEDER_TAP_INTERVAL);

            builder.pop();
        }
    }
}
