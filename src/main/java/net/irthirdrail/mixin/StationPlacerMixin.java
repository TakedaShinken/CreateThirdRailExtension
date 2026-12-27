package net.irthirdrail.mixin;

import com.infiniterailways.graph.LineTier;
import com.infiniterailways.placement.StationPlacer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irthirdrail.pipeline.ThirdRailOrchestrator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Captures the station's {@link LineTier} immediately before {@code OverheadWires.stringStation}
 * is called inside {@code StationPlacer.placeStationInternal}.
 */
@Mixin(value = StationPlacer.class, remap = false)
public class StationPlacerMixin {
    @WrapOperation(
            method = "placeStationInternal",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/infiniterailways/graph/LineTier;stationTier(J)Lcom/infiniterailways/graph/LineTier;"
            )
    )
    private static LineTier irthirdrail$captureStationTier(long nodeKey, Operation<LineTier> original) {
        LineTier tier = original.call(nodeKey);
        ThirdRailOrchestrator.setCurrentStationTier(tier);
        return tier;
    }
}
