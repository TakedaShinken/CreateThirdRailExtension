package net.irthirdrail.mixin;

import com.infiniterailways.graph.LineTier;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.pipeline.ThirdRailOrchestrator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Allows independent overhead wire ON/OFF per line tier (including dual electrification
 * coexistence with third rail) via {@link ThirdRailConfig}.
 */
@Mixin(value = LineTier.class, remap = false)
public class LineTierMixin {
    @ModifyReturnValue(method = "overheadWires", at = @At("RETURN"))
    private boolean irthirdrail$overrideOverheadWires(boolean original) {
        if (!ThirdRailConfig.COMMON_SPEC.isLoaded()) {
            return original;
        }
        return ThirdRailOrchestrator.isOverheadEnabledFor((LineTier) (Object) this);
    }
}
