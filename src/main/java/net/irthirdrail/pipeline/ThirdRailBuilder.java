package net.irthirdrail.pipeline;

import java.util.ArrayList;
import java.util.List;
import net.irthirdrail.ThirdRailExtensionMod;
import net.irthirdrail.compat.ElectroEnergeticsAdapter;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.geometry.BypassPathPlanner;
import net.irthirdrail.geometry.FeederLinePlanner;
import net.irthirdrail.geometry.GridPos;
import net.irthirdrail.geometry.PlacementPolicy;
import net.irthirdrail.geometry.ThirdRailSpanPlanner;
import net.irthirdrail.geometry.TrackPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * Places third-rail support connectors, wires {@code iron_rail} spans, bridges gaps with
 * {@code heavily_insulated} underground/under-bridge bypasses, stitches segment/station endpoints,
 * and optionally lays parallel feeder cables.
 */
public final class ThirdRailBuilder {
    private static final double ENDPOINT_STITCH_DIRECT_RADIUS = 7.5;
    private static final double ENDPOINT_STITCH_CROSS_RADIUS = 9.0;

    private ThirdRailBuilder() {
    }

    public static void buildTrackThirdRail(
            ServerLevel level,
            List<TrackPoint> centerline,
            int sideSign,
            List<PlacementPolicy.GapInterval> gaps,
            boolean underPlatformClearance
    ) {
        if (centerline == null || centerline.size() < 2) {
            return;
        }
        double maxSpan = ElectroEnergeticsAdapter.maxThirdRailSpanLength();
        double maxInsulated = ElectroEnergeticsAdapter.maxInsulatedSpanLength();
        List<ThirdRailSpanPlanner.PlannedRun> runs = ThirdRailSpanPlanner.planWithGaps(
                centerline,
                sideSign,
                ThirdRailSpanPlanner.DEFAULT_LATERAL_OFFSET,
                maxSpan,
                ThirdRailSpanPlanner.DEFAULT_MAX_CHORD_ERROR,
                gaps
        );
        if (runs.isEmpty()) {
            return;
        }

        List<List<BlockPos>> placedRuns = new ArrayList<>(runs.size());
        for (ThirdRailSpanPlanner.PlannedRun run : runs) {
            List<BlockPos> placed = placeAndWireRun(level, centerline, run, maxSpan, underPlatformClearance);
            if (!placed.isEmpty()) {
                placedRuns.add(placed);
            }
        }
        if (placedRuns.isEmpty()) {
            return;
        }

        // Bridge interrupted runs (junctions / crossovers / obstacle gaps) with heavily insulated cables
        if (ThirdRailConfig.COMMON.bridgeGapsWithUndergroundCable.get()) {
            for (int i = 1; i < placedRuns.size(); i++) {
                BlockPos endOfPrev = placedRuns.get(i - 1).getLast();
                BlockPos startOfNext = placedRuns.get(i).getFirst();
                buildBypass(level, endOfPrev, startOfNext, maxInsulated);
            }
        }

        // Stitch overall start and end endpoints to already-built neighboring segments or stations
        BlockPos overallStart = placedRuns.getFirst().getFirst();
        BlockPos overallEnd = placedRuns.getLast().getLast();
        stitchEndpoint(level, overallStart, placedRuns.getFirst(), maxSpan, maxInsulated);
        stitchEndpoint(level, overallEnd, placedRuns.getLast(), maxSpan, maxInsulated);

        // Optional physical parallel feeder cable for vanilla-resistance long-distance mitigation
        if (ThirdRailConfig.COMMON.enableParallelFeeder.get()) {
            int tapInterval = ThirdRailConfig.COMMON.feederTapInterval.get();
            for (List<BlockPos> run : placedRuns) {
                buildParallelFeeder(level, run, tapInterval, maxInsulated);
            }
        }
    }

    private static List<BlockPos> placeAndWireRun(
            ServerLevel level,
            List<TrackPoint> centerline,
            ThirdRailSpanPlanner.PlannedRun run,
            double maxSpan,
            boolean underPlatformClearance
    ) {
        List<BlockPos> placed = new ArrayList<>(run.nodes().size());
        TrackPoint fallbackTangent = centerline.getLast().subtract(centerline.getFirst()).normalizeHorizontal();

        for (int i = 0; i < run.nodes().size(); i++) {
            ThirdRailSpanPlanner.PlannedNode node = run.nodes().get(i);
            BlockPos preferred = new BlockPos(node.blockPos().x(), node.blockPos().y(), node.blockPos().z());
            TrackPoint tangent = localTangent(run.nodes(), i, fallbackTangent);
            BlockPos safePos = StructureClearanceChecker.resolveSafeTracksidePos(level, preferred, tangent, underPlatformClearance);
            if (safePos == null) {
                continue;
            }
            if (!placed.isEmpty() && placed.getLast().equals(safePos)) {
                continue;
            }
            Direction facing = StructureClearanceChecker.resolveTracksideFacing(level, safePos);
            if (ElectroEnergeticsAdapter.placeSupportConnector(level, safePos, facing, true)) {
                placed.add(safePos);
            }
        }

        boolean bridgeGaps = ThirdRailConfig.COMMON.bridgeGapsWithUndergroundCable.get();
        double maxInsulated = ElectroEnergeticsAdapter.maxInsulatedSpanLength();

        for (int i = 1; i < placed.size(); i++) {
            BlockPos a = placed.get(i - 1);
            BlockPos b = placed.get(i);
            double dist = Math.sqrt(a.distSqr(b));
            if (dist <= maxSpan + 0.5) {
                ElectroEnergeticsAdapter.connectSpan(level, a, b, ElectroEnergeticsAdapter.WireKind.IRON_RAIL, true);
            } else if (bridgeGaps) {
                // If an obstacle forced skipping a support node, bridge electrically so power stays unbroken
                buildBypass(level, a, b, maxInsulated);
            }
        }
        return placed;
    }

    private static TrackPoint localTangent(List<ThirdRailSpanPlanner.PlannedNode> nodes, int index, TrackPoint fallback) {
        if (nodes.size() < 2) {
            return fallback;
        }
        int lo = Math.max(0, index - 1);
        int hi = Math.min(nodes.size() - 1, index + 1);
        TrackPoint d = nodes.get(hi).idealPos().subtract(nodes.get(lo).idealPos());
        return d.horizontalLength() < 1.0E-5 ? fallback : d.normalizeHorizontal();
    }

    public static void buildBypass(ServerLevel level, BlockPos from, BlockPos to, double maxInsulatedSpan) {
        if (from.equals(to)) {
            return;
        }
        if (ElectroEnergeticsAdapter.isConnected(level, from, to)) {
            return;
        }
        List<GridPos> planned = BypassPathPlanner.planBypass(
                new GridPos(from.getX(), from.getY(), from.getZ()),
                new GridPos(to.getX(), to.getY(), to.getZ()),
                -2,
                maxInsulatedSpan
        );
        if (planned.size() < 2) {
            return;
        }

        List<BlockPos> actual = new ArrayList<>(planned.size());
        actual.add(from);
        for (int i = 1; i < planned.size() - 1; i++) {
            GridPos gp = planned.get(i);
            BlockPos target = new BlockPos(gp.x(), gp.y(), gp.z());
            BlockPos safe = StructureClearanceChecker.resolveSafeRelayPos(level, target);
            if (safe == null) {
                continue;
            }
            Direction facing = StructureClearanceChecker.resolveRelayFacing(level, safe);
            if (ElectroEnergeticsAdapter.placeSupportConnector(level, safe, facing, false)) {
                if (!actual.getLast().equals(safe)) {
                    actual.add(safe);
                }
            }
        }
        if (!actual.getLast().equals(to)) {
            actual.add(to);
        }

        for (int i = 1; i < actual.size(); i++) {
            BlockPos a = actual.get(i - 1);
            BlockPos b = actual.get(i);
            if (Math.sqrt(a.distSqr(b)) <= maxInsulatedSpan + 4.0) {
                ElectroEnergeticsAdapter.connectSpan(level, a, b, ElectroEnergeticsAdapter.WireKind.HEAVILY_INSULATED, true);
            }
        }
    }

    private static void buildParallelFeeder(ServerLevel level, List<BlockPos> railRun, int tapInterval, double maxInsulatedSpan) {
        if (railRun.size() < 2) {
            return;
        }
        List<GridPos> railGrid = new ArrayList<>(railRun.size());
        for (BlockPos p : railRun) {
            railGrid.add(new GridPos(p.getX(), p.getY(), p.getZ()));
        }
        FeederLinePlanner.FeederPlan plan = FeederLinePlanner.planFeeder(railGrid, -2, tapInterval, maxInsulatedSpan);
        if (plan.feederNodes().isEmpty()) {
            return;
        }

        // Map planned feeder grid positions to actual placed safe BlockPos
        java.util.Map<GridPos, BlockPos> placedMap = new java.util.HashMap<>();
        for (GridPos gp : plan.feederNodes()) {
            BlockPos safe = StructureClearanceChecker.resolveSafeRelayPos(level, new BlockPos(gp.x(), gp.y(), gp.z()));
            if (safe != null) {
                Direction facing = StructureClearanceChecker.resolveRelayFacing(level, safe);
                if (ElectroEnergeticsAdapter.placeSupportConnector(level, safe, facing, false)) {
                    placedMap.put(gp, safe);
                }
            }
        }

        for (FeederLinePlanner.WireEdge edge : plan.feederSpans()) {
            BlockPos a = placedMap.get(edge.a());
            BlockPos b = placedMap.get(edge.b());
            if (a != null && b != null && !a.equals(b)) {
                ElectroEnergeticsAdapter.connectSpan(level, a, b, ElectroEnergeticsAdapter.WireKind.HEAVILY_INSULATED, true);
            }
        }
        for (FeederLinePlanner.WireEdge tap : plan.tapSpans()) {
            BlockPos feederPos = placedMap.get(tap.a());
            BlockPos railPos = new BlockPos(tap.b().x(), tap.b().y(), tap.b().z());
            if (feederPos != null && !feederPos.equals(railPos)) {
                ElectroEnergeticsAdapter.connectSpan(level, feederPos, railPos, ElectroEnergeticsAdapter.WireKind.HEAVILY_INSULATED, true);
            }
        }
    }

    /**
     * Stitches an endpoint of a newly built segment/station to nearby pre-existing third-rail connectors
     * (direct {@code iron_rail} if aligned within span limit, or underground {@code heavily_insulated}
     * cross-bypass if a station side override flipped the third rail to the opposite side).
     */
    private static void stitchEndpoint(
            ServerLevel level,
            BlockPos endpoint,
            List<BlockPos> ownRun,
            double maxRailSpan,
            double maxInsulatedSpan
    ) {
        int searchR = (int) Math.ceil(ENDPOINT_STITCH_CROSS_RADIUS);
        BlockPos bestDirect = null;
        double bestDirectDistSq = Double.POSITIVE_INFINITY;
        BlockPos bestCross = null;
        double bestCrossDistSq = Double.POSITIVE_INFINITY;

        for (int dx = -searchR; dx <= searchR; dx++) {
            for (int dz = -searchR; dz <= searchR; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos cand = endpoint.offset(dx, dy, dz);
                    if (ownRun.contains(cand) || !ElectroEnergeticsAdapter.isLoaded(level, cand)) {
                        continue;
                    }
                    if (!ElectroEnergeticsAdapter.isConnector(level.getBlockState(cand))) {
                        continue;
                    }
                    if (ElectroEnergeticsAdapter.isConnected(level, endpoint, cand)) {
                        return; // Already stitched
                    }
                    double d2 = endpoint.distSqr(cand);
                    if (d2 <= Math.min(maxRailSpan, ENDPOINT_STITCH_DIRECT_RADIUS) * Math.min(maxRailSpan, ENDPOINT_STITCH_DIRECT_RADIUS)) {
                        if (d2 < bestDirectDistSq) {
                            bestDirectDistSq = d2;
                            bestDirect = cand;
                        }
                    } else if (d2 <= ENDPOINT_STITCH_CROSS_RADIUS * ENDPOINT_STITCH_CROSS_RADIUS) {
                        if (d2 < bestCrossDistSq) {
                            bestCrossDistSq = d2;
                            bestCross = cand;
                        }
                    }
                }
            }
        }

        if (bestDirect != null) {
            // Check whether straight segment between endpoint and bestDirect would cross a track block
            if (crossesTrackBetween(level, endpoint, bestDirect)) {
                if (ThirdRailConfig.COMMON.bridgeGapsWithUndergroundCable.get()) {
                    buildBypass(level, endpoint, bestDirect, maxInsulatedSpan);
                }
            } else {
                ElectroEnergeticsAdapter.connectSpan(level, endpoint, bestDirect, ElectroEnergeticsAdapter.WireKind.IRON_RAIL, true);
            }
        } else if (bestCross != null && ThirdRailConfig.COMMON.bridgeGapsWithUndergroundCable.get()) {
            buildBypass(level, endpoint, bestCross, maxInsulatedSpan);
        } else {
            ThirdRailExtensionMod.LOGGER.trace("No neighboring third-rail endpoint found near {}", endpoint);
        }
    }

    private static boolean crossesTrackBetween(ServerLevel level, BlockPos a, BlockPos b) {
        int steps = Math.max(2, (int) Math.ceil(Math.sqrt(a.distSqr(b)) * 2.0));
        for (int i = 1; i < steps; i++) {
            double f = (double) i / steps;
            BlockPos mid = BlockPos.containing(
                    a.getX() + 0.5 + (b.getX() - a.getX()) * f,
                    a.getY() + 0.5 + (b.getY() - a.getY()) * f,
                    a.getZ() + 0.5 + (b.getZ() - a.getZ()) * f
            );
            if (ElectroEnergeticsAdapter.isLoaded(level, mid)
                    && level.getBlockState(mid).getBlock() instanceof com.simibubi.create.content.trains.track.ITrackBlock) {
                return true;
            }
        }
        return false;
    }
}
