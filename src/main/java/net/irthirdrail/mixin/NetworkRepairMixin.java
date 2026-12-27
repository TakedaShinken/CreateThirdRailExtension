package net.irthirdrail.mixin;

import com.infiniterailways.graph.LineTier;
import com.infiniterailways.graph.NodeGraph;
import com.infiniterailways.placement.NetworkRepair;
import com.infiniterailways.placement.StationPlacer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.persistence.PendingConnectionSavedData;
import net.irthirdrail.pipeline.ThirdRailOrchestrator;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Ensures {@code /railway repair} also idempotently flushes deferred third-rail connections
 * and restores missing station third-rail spans even when the station structure itself is standing.
 */
@Mixin(value = NetworkRepair.class, remap = false)
public class NetworkRepairMixin {
    @WrapOperation(
            method = "check",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/infiniterailways/placement/StationPlacer;isStanding(Lnet/minecraft/server/level/ServerLevel;Lcom/infiniterailways/graph/NodeGraph$StationNode;)Z"
            )
    )
    private static boolean irthirdrail$repairStandingStationThirdRail(
            ServerLevel level,
            NodeGraph.StationNode node,
            Operation<Boolean> original
    ) {
        boolean standing = original.call(level, node);
        if (standing && ThirdRailConfig.COMMON_SPEC.isLoaded()) {
            StationPlacer.StationExitInfo info = StationPlacer.getExitInfo(node);
            if (info != null && info.layout() != null) {
                long key = NodeGraph.identity(node);
                ThirdRailOrchestrator.setCurrentStationTier(LineTier.stationTier(key));
                try {
                    ThirdRailOrchestrator.onStationPlaced(level, info.layout());
                } finally {
                    ThirdRailOrchestrator.clearCurrentStationTier();
                }
            }
            PendingConnectionSavedData.get(level).flushAllLoaded(level);
        }
        return standing;
    }

    @WrapOperation(
            method = "check",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/infiniterailways/placement/SegmentTrackPlacer;isLaid(Lnet/minecraft/server/level/ServerLevel;Lcom/infiniterailways/terrain/RoutePathfinder$Waypoint;Lcom/infiniterailways/terrain/RoutePathfinder$Waypoint;)Z"
            )
    )
    private static boolean irthirdrail$flushPendingOnSegmentRepair(
            ServerLevel level,
            com.infiniterailways.terrain.RoutePathfinder.Waypoint p0,
            com.infiniterailways.terrain.RoutePathfinder.Waypoint p1,
            Operation<Boolean> original
    ) {
        boolean laid = original.call(level, p0, p1);
        if (laid && ThirdRailConfig.COMMON_SPEC.isLoaded()) {
            PendingConnectionSavedData.get(level).flushAllLoaded(level);
        }
        return laid;
    }
}
