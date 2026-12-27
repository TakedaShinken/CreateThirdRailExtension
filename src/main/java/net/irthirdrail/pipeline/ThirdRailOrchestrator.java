package net.irthirdrail.pipeline;

import com.infiniterailways.graph.LineTier;
import com.infiniterailways.placement.StationCatalog;
import com.infiniterailways.terrain.RoutePathfinder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.irthirdrail.ThirdRailExtensionMod;
import net.irthirdrail.compat.InfiniteRailwaysBridge;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.geometry.PlacementPolicy;
import net.irthirdrail.geometry.TrackPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Top-level orchestrator invoked by minimal Mixin hooks from Create: Infinite Railways.
 * Coordinates independent overhead/third-rail toggles, dual-track geometry, junction gap detection,
 * continuous station third-rail placement, and repair idempotency.
 */
public final class ThirdRailOrchestrator {
    private static final double JUNCTION_EXCLUSION_RADIUS = 2.9;
    private static final ThreadLocal<LineTier> CURRENT_STATION_TIER = new ThreadLocal<>();

    private ThirdRailOrchestrator() {
    }

    public static void setCurrentStationTier(LineTier tier) {
        CURRENT_STATION_TIER.set(tier);
    }

    public static void clearCurrentStationTier() {
        CURRENT_STATION_TIER.remove();
    }

    public static boolean isOverheadEnabledFor(LineTier tier) {
        PlacementPolicy.LineKind kind = tier == LineTier.BRANCH ? PlacementPolicy.LineKind.BRANCH : PlacementPolicy.LineKind.MAIN;
        return PlacementPolicy.resolveElectrification(
                kind,
                ThirdRailConfig.COMMON.mainLineOverhead.get(),
                ThirdRailConfig.COMMON.mainLineThirdRail.get(),
                ThirdRailConfig.COMMON.branchLineOverhead.get(),
                ThirdRailConfig.COMMON.branchLineThirdRail.get()
        ).overhead();
    }

    public static boolean isThirdRailEnabledFor(LineTier tier) {
        PlacementPolicy.LineKind kind = tier == LineTier.BRANCH ? PlacementPolicy.LineKind.BRANCH : PlacementPolicy.LineKind.MAIN;
        return PlacementPolicy.resolveElectrification(
                kind,
                ThirdRailConfig.COMMON.mainLineOverhead.get(),
                ThirdRailConfig.COMMON.mainLineThirdRail.get(),
                ThirdRailConfig.COMMON.branchLineOverhead.get(),
                ThirdRailConfig.COMMON.branchLineThirdRail.get()
        ).thirdRail();
    }

    public static boolean isThirdRailEnabledForAny(Set<LineTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            return isThirdRailEnabledFor(LineTier.MAIN);
        }
        for (LineTier t : tiers) {
            if (isThirdRailEnabledFor(t)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Entrypoint invoked at TAIL of {@code OverheadWires.string(...)}.
     */
    public static void onSegmentPlaced(
            ServerLevel level,
            RoutePathfinder.Waypoint p0,
            RoutePathfinder.Waypoint p1,
            List<?> tracks,
            List<Integer> sides,
            List<?> allLaid
    ) {
        if (tracks == null || tracks.isEmpty()) {
            return;
        }
        Set<LineTier> tiers = InfiniteRailwaysBridge.segmentTiers(p0, p1);
        if (!isThirdRailEnabledForAny(tiers)) {
            return;
        }

        try {
            List<List<TrackPoint>> mainLines = new ArrayList<>(tracks.size());
            Set<Object> mainSet = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Object t : tracks) {
                mainSet.add(t);
                List<TrackPoint> cl = InfiniteRailwaysBridge.extractCenterline(t);
                if (cl.size() >= 2) {
                    mainLines.add(cl);
                }
            }
            if (mainLines.isEmpty()) {
                return;
            }

            // Collect crossover/turnout tracks laid in this segment plus neighboring crossing tracks
            List<List<TrackPoint>> crossingLines = new ArrayList<>();
            if (ThirdRailConfig.COMMON.skipJunctions.get()) {
                if (allLaid != null && allLaid.size() > tracks.size()) {
                    for (Object extra : allLaid) {
                        if (!mainSet.contains(extra)) {
                            List<TrackPoint> cl = InfiniteRailwaysBridge.extractCenterline(extra);
                            if (cl.size() >= 2) {
                                crossingLines.add(cl);
                            }
                        }
                    }
                }
                double[] bounds = computeBounds(mainLines);
                Object ownKey = InfiniteRailwaysBridge.segmentKey(p0, p1);
                List<List<TrackPoint>> around = InfiniteRailwaysBridge.nearbyTrackCenterlines(
                        level, ownKey, bounds[0] - 8.0, bounds[1] + 8.0, bounds[2] - 8.0, bounds[3] + 8.0);
                crossingLines.addAll(around);
            }

            boolean isDual = mainLines.size() == 2;
            PlacementPolicy.SingleTrackSide singleSide = ThirdRailConfig.COMMON.singleTrackSide.get();
            PlacementPolicy.DualTrackPlacement dualPlacement = ThirdRailConfig.COMMON.dualTrackPlacement.get();

            for (int i = 0; i < mainLines.size(); i++) {
                List<TrackPoint> line = mainLines.get(i);
                int dualOuterSign = 0;
                if (isDual) {
                    List<TrackPoint> other = mainLines.get(1 - i);
                    dualOuterSign = computeDualOuterSign(line, other);
                } else if (sides != null && i < sides.size() && sides.get(i) != 0) {
                    dualOuterSign = Integer.signum(sides.get(i));
                }

                int chosenSide = PlacementPolicy.resolveTrackSide(isDual, dualOuterSign, singleSide, dualPlacement);
                List<PlacementPolicy.GapInterval> gaps = ThirdRailConfig.COMMON.skipJunctions.get()
                        ? computeJunctionGaps(line, crossingLines)
                        : List.of();

                ThirdRailBuilder.buildTrackThirdRail(level, line, chosenSide, gaps, false);
            }
        } catch (RuntimeException e) {
            ThirdRailExtensionMod.LOGGER.warn("Third-rail generation failed for segment {} -> {}: {}", p0, p1, e.toString());
        }
    }

    /**
     * Entrypoint invoked at TAIL of {@code OverheadWires.stringStation(...)}.
     * Continuously lays third rail inside stations so stopped trains never lose power.
     */
    public static void onStationPlaced(ServerLevel level, StationCatalog.Layout layout) {
        if (layout == null || !ThirdRailConfig.COMMON.stationThirdRail.get()) {
            return;
        }
        LineTier tier = CURRENT_STATION_TIER.get();
        if (tier == null) {
            tier = LineTier.MAIN;
        }
        if (!isThirdRailEnabledFor(tier)) {
            return;
        }

        try {
            List<Integer> tracks = layout.tracks();
            if (tracks == null || tracks.isEmpty()) {
                return;
            }
            boolean isDual = tracks.size() >= 2;
            boolean stationOverride = ThirdRailConfig.COMMON.stationSideOverride.get();
            PlacementPolicy.SingleTrackSide singleSide = ThirdRailConfig.COMMON.singleTrackSide.get();
            PlacementPolicy.DualTrackPlacement dualPlacement = ThirdRailConfig.COMMON.dualTrackPlacement.get();

            for (int i = 0; i < tracks.size(); i++) {
                int lateral = tracks.get(i);
                BlockPos low = layout.trackBlock(lateral, layout.trackLow());
                BlockPos high = layout.trackBlock(lateral, layout.trackHigh());
                List<TrackPoint> line = List.of(
                        new TrackPoint(low.getX() + 0.5, low.getY() + 0.1875, low.getZ() + 0.5),
                        new TrackPoint(high.getX() + 0.5, high.getY() + 0.1875, high.getZ() + 0.5)
                );

                int dualOuterSign = 0;
                if (isDual) {
                    int partnerIdx = (i & 1) == 0 ? Math.min(i + 1, tracks.size() - 1) : i - 1;
                    if (partnerIdx != i) {
                        int partnerLat = tracks.get(partnerIdx);
                        BlockPos partnerLow = layout.trackBlock(partnerLat, layout.trackLow());
                        BlockPos partnerHigh = layout.trackBlock(partnerLat, layout.trackHigh());
                        List<TrackPoint> partnerLine = List.of(
                                new TrackPoint(partnerLow.getX() + 0.5, partnerLow.getY() + 0.1875, partnerLow.getZ() + 0.5),
                                new TrackPoint(partnerHigh.getX() + 0.5, partnerHigh.getY() + 0.1875, partnerHigh.getZ() + 0.5)
                        );
                        dualOuterSign = computeDualOuterSign(line, partnerLine);
                    }
                }

                int defaultSide = PlacementPolicy.resolveTrackSide(isDual, dualOuterSign, singleSide, dualPlacement);
                StationPlatformDetector.PlatformSides platforms = StationPlatformDetector.detect(level, layout, lateral);
                PlacementPolicy.StationSideDecision decision = PlacementPolicy.resolveStationSide(
                        platforms.onLeft(),
                        platforms.onRight(),
                        defaultSide,
                        stationOverride
                );

                ThirdRailBuilder.buildTrackThirdRail(
                        level,
                        line,
                        decision.sideSign(),
                        List.of(),
                        decision.underPlatformClearance()
                );
            }
        } catch (RuntimeException e) {
            ThirdRailExtensionMod.LOGGER.warn("Third-rail station generation failed for {}: {}", layout.id(), e.toString());
        }
    }

    /**
     * Computes which side (+1 = right of travel tangent, -1 = left) points AWAY from the parallel partner track.
     */
    private static int computeDualOuterSign(List<TrackPoint> own, List<TrackPoint> partner) {
        TrackPoint ownMid = own.get(own.size() / 2);
        TrackPoint ownTangent = own.getLast().subtract(own.getFirst()).normalizeHorizontal();
        TrackPoint right = ownTangent.horizontalRightNormal();

        // Nearest point on partner track to ownMid
        TrackPoint nearestPartner = partner.get(partner.size() / 2);
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (TrackPoint p : partner) {
            double d2 = ownMid.subtract(p).lengthSquared();
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                nearestPartner = p;
            }
        }
        TrackPoint toPartner = nearestPartner.subtract(ownMid);
        double dotRight = toPartner.x() * right.x() + toPartner.z() * right.z();
        // If partner is on our right (+), outer is on our left (-1), and vice versa.
        return dotRight >= 0.0 ? -1 : 1;
    }

    private static double[] computeBounds(List<List<TrackPoint>> lines) {
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (List<TrackPoint> line : lines) {
            for (TrackPoint p : line) {
                minX = Math.min(minX, p.x());
                maxX = Math.max(maxX, p.x());
                minZ = Math.min(minZ, p.z());
                maxZ = Math.max(maxZ, p.z());
            }
        }
        return new double[]{minX, maxX, minZ, maxZ};
    }

    /**
     * Detects arc-length intervals along {@code own} where a crossover/turnout/crossing track passes
     * within {@link #JUNCTION_EXCLUSION_RADIUS} (ignoring simple parallel tracks and direct end-to-end continuations).
     */
    private static List<PlacementPolicy.GapInterval> computeJunctionGaps(
            List<TrackPoint> own,
            List<List<TrackPoint>> others
    ) {
        if (others.isEmpty() || own.size() < 2) {
            return List.of();
        }
        double[] arc = new double[own.size()];
        for (int i = 1; i < own.size(); i++) {
            arc[i] = arc[i - 1] + own.get(i - 1).distanceTo(own.get(i));
        }
        double totalLen = arc[arc.length - 1];
        if (totalLen < 2.0) {
            return List.of();
        }

        List<PlacementPolicy.GapInterval> gaps = new ArrayList<>();
        for (List<TrackPoint> other : others) {
            if (other.size() < 2) {
                continue;
            }
            // Skip if 'other' is simply an aligned end-to-end continuation at start or end of 'own'
            if (isSimpleContinuation(own, other)) {
                continue;
            }
            boolean inside = false;
            double gapStart = 0.0;
            for (int i = 0; i < own.size(); i++) {
                TrackPoint p = own.get(i);
                double d = minHorizontalDistanceToPolyline(p, other);
                if (d < JUNCTION_EXCLUSION_RADIUS) {
                    if (!inside) {
                        inside = true;
                        gapStart = Math.max(0.0, arc[i] - 1.5);
                    }
                } else if (inside) {
                    inside = false;
                    gaps.add(new PlacementPolicy.GapInterval(gapStart, Math.min(totalLen, arc[i] + 1.5)));
                }
            }
            if (inside) {
                gaps.add(new PlacementPolicy.GapInterval(gapStart, totalLen));
            }
        }
        return gaps;
    }

    private static boolean isSimpleContinuation(List<TrackPoint> own, List<TrackPoint> other) {
        TrackPoint ownStart = own.getFirst();
        TrackPoint ownEnd = own.getLast();
        TrackPoint otherStart = other.getFirst();
        TrackPoint otherEnd = other.getLast();

        // Check if endpoints touch and tracks do not overlap in the interior
        boolean touchesEnd = ownStart.horizontalDistanceTo(otherStart) < 1.2
                || ownStart.horizontalDistanceTo(otherEnd) < 1.2
                || ownEnd.horizontalDistanceTo(otherStart) < 1.2
                || ownEnd.horizontalDistanceTo(otherEnd) < 1.2;
        if (!touchesEnd) {
            return false;
        }
        // Check interior points of 'other' are away from interior of 'own'
        TrackPoint ownMid = own.get(own.size() / 2);
        TrackPoint otherMid = other.get(other.size() / 2);
        return ownMid.horizontalDistanceTo(otherMid) > 4.0
                && minHorizontalDistanceToPolyline(ownMid, other) > JUNCTION_EXCLUSION_RADIUS;
    }

    private static double minHorizontalDistanceToPolyline(TrackPoint p, List<TrackPoint> poly) {
        double best = Double.POSITIVE_INFINITY;
        for (int i = 1; i < poly.size(); i++) {
            TrackPoint a = poly.get(i - 1);
            TrackPoint b = poly.get(i);
            if (Math.abs(p.y() - 0.5 * (a.y() + b.y())) > 2.5) {
                continue;
            }
            double dx = b.x() - a.x();
            double dz = b.z() - a.z();
            double len2 = dx * dx + dz * dz;
            double t = len2 < 1.0E-9 ? 0.0 : ((p.x() - a.x()) * dx + (p.z() - a.z()) * dz) / len2;
            t = Math.max(0.0, Math.min(1.0, t));
            double px = a.x() + dx * t;
            double pz = a.z() + dz * t;
            best = Math.min(best, Math.hypot(p.x() - px, p.z() - pz));
        }
        return best;
    }
}
