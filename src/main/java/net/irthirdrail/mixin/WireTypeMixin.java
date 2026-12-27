package net.irthirdrail.mixin;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.simulation.WireType;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.irthirdrail.compat.ThirdRailResistanceHelper;
import net.irthirdrail.config.ThirdRailConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Applies optional electrical resistance and thermal limit mitigation strictly to
 * {@code electroenergetics:iron_rail} (third rail), leaving catenary and all other wires untouched.
 */
@Mixin(value = WireType.class, remap = false)
public class WireTypeMixin {
    @ModifyReturnValue(method = "getResistance", at = @At("RETURN"))
    private double irthirdrail$mitigateThirdRailResistance(double original) {
        if (!ThirdRailConfig.COMMON_SPEC.isLoaded() || !CEEWireTypes.IRON_RAIL.isBound()) {
            return original;
        }
        if ((Object) this != CEEWireTypes.IRON_RAIL.get()) {
            return original;
        }
        return ThirdRailResistanceHelper.effectiveResistance(
                original,
                ThirdRailConfig.COMMON.resistanceMitigationMode.get(),
                ThirdRailConfig.COMMON.customResistanceMultiplier.get()
        );
    }

    @ModifyReturnValue(method = "getMaxTemperature", at = @At("RETURN"))
    private double irthirdrail$mitigateThirdRailMaxTemp(double original) {
        if (!ThirdRailConfig.COMMON_SPEC.isLoaded() || !CEEWireTypes.IRON_RAIL.isBound()) {
            return original;
        }
        if ((Object) this != CEEWireTypes.IRON_RAIL.get()) {
            return original;
        }
        return ThirdRailResistanceHelper.effectiveMaxTemperature(
                original,
                ThirdRailConfig.COMMON.maxTemperatureMultiplier.get()
        );
    }
}
