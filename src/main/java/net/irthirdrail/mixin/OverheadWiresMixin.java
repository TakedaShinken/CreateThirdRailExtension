package net.irthirdrail.mixin;

import com.infiniterailways.placement.OverheadWires;
import com.infiniterailways.placement.StationCatalog;
import com.infiniterailways.terrain.RoutePathfinder;
import java.util.List;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.pipeline.ThirdRailOrchestrator;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minimal RETURN delegation hooks on {@link OverheadWires} for both track segments and stations.
 * Uses {@code @At("RETURN")} so hooks fire on early returns when overhead wires are disabled
 * as well as on normal returns after overhead masts/wires are placed when coexisting.
 */
@Mixin(value = OverheadWires.class, remap = false)
public class OverheadWiresMixin {
    @Inject(method = "string", at = @At("RETURN"))
    private static void irthirdrail$onStringSegment(
            ServerLevel level,
            RoutePathfinder.Waypoint p0,
            RoutePathfinder.Waypoint p1,
            List<?> tracks,
            List<Integer> sides,
            List<?> laid,
            CallbackInfo ci
    ) {
        if (!ThirdRailConfig.COMMON_SPEC.isLoaded()) {
            return;
        }
        ThirdRailOrchestrator.onSegmentPlaced(level, p0, p1, tracks, sides, laid);
    }

    @Inject(method = "stringStation", at = @At("RETURN"))
    private static void irthirdrail$onStringStation(
            ServerLevel level,
            StationCatalog.Layout layout,
            boolean wired,
            CallbackInfo ci
    ) {
        try {
            if (ThirdRailConfig.COMMON_SPEC.isLoaded()) {
                ThirdRailOrchestrator.onStationPlaced(level, layout);
            }
        } finally {
            ThirdRailOrchestrator.clearCurrentStationTier();
        }
    }
}
