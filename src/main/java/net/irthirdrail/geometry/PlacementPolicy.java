package net.irthirdrail.geometry;

import java.util.List;

/**
 * Policy logic for independent overhead/third-rail toggles, track side selection, and station continuity.
 */
public final class PlacementPolicy {
    public enum LineKind {
        MAIN,
        BRANCH
    }

    public enum SingleTrackSide {
        LEFT,
        RIGHT
    }

    public enum DualTrackPlacement {
        OUTER,
        INNER
    }

    public record ElectrificationRule(boolean overhead, boolean thirdRail) {
    }

    public record StationSideDecision(int sideSign, boolean underPlatformClearance) {
    }

    public record GapInterval(double startS, double endS) {
    }

    private PlacementPolicy() {
    }

    public static ElectrificationRule resolveElectrification(
            LineKind kind,
            boolean mainOverhead,
            boolean mainThirdRail,
            boolean branchOverhead,
            boolean branchThirdRail
    ) {
        return kind == LineKind.BRANCH
                ? new ElectrificationRule(branchOverhead, branchThirdRail)
                : new ElectrificationRule(mainOverhead, mainThirdRail);
    }

    /**
     * Resolves side sign (+1 = right of travel tangent, -1 = left of travel tangent).
     */
    public static int resolveTrackSide(
            boolean isDual,
            int dualOuterSign,
            SingleTrackSide singleSide,
            DualTrackPlacement dualPlacement
    ) {
        if (isDual && dualOuterSign != 0) {
            int outer = dualOuterSign > 0 ? 1 : -1;
            return dualPlacement == DualTrackPlacement.INNER ? -outer : outer;
        }
        return singleSide == SingleTrackSide.LEFT ? -1 : 1;
    }

    /**
     * Resolves station track side while guaranteeing continuous electrification inside stations
     * (never interrupts power on dual-sided platforms).
     */
    public static StationSideDecision resolveStationSide(
            boolean platformOnLeft,
            boolean platformOnRight,
            int defaultSideSign,
            boolean stationSideOverride
    ) {
        int normalizedDefault = defaultSideSign < 0 ? -1 : 1;
        if (!stationSideOverride) {
            return new StationSideDecision(normalizedDefault, false);
        }
        if (platformOnLeft && !platformOnRight) {
            return new StationSideDecision(1, false);
        }
        if (platformOnRight && !platformOnLeft) {
            return new StationSideDecision(-1, false);
        }
        if (platformOnLeft && platformOnRight) {
            // Dual-sided platform: keep power continuous via under-platform clearance placement.
            return new StationSideDecision(normalizedDefault, true);
        }
        return new StationSideDecision(normalizedDefault, false);
    }

    public static boolean isInAnyGap(double arcS, List<GapInterval> gaps) {
        if (gaps == null || gaps.isEmpty()) {
            return false;
        }
        for (GapInterval gap : gaps) {
            if (arcS >= gap.startS() - 1.0E-6 && arcS <= gap.endS() + 1.0E-6) {
                return true;
            }
        }
        return false;
    }
}
