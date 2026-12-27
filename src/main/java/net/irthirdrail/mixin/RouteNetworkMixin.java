package net.irthirdrail.mixin;

import com.infiniterailways.network.RouteNetwork;
import net.irthirdrail.persistence.PendingConnectionSavedData;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clears deferred cross-chunk third-rail connection entries when {@code /railway reset confirm} runs.
 */
@Mixin(value = RouteNetwork.class, remap = false)
public class RouteNetworkMixin {
    @Inject(method = "reset", at = @At("RETURN"))
    private static void irthirdrail$onReset(MinecraftServer server, CallbackInfoReturnable<String> cir) {
        PendingConnectionSavedData.clearAll(server);
    }
}
