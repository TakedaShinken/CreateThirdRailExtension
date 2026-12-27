package net.irthirdrail;

import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.irthirdrail.config.ThirdRailConfig;
import net.irthirdrail.persistence.ChunkConnectionHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ThirdRailExtensionMod.MOD_ID)
public final class ThirdRailExtensionMod {
    public static final String MOD_ID = "infiniterailways_thirdrail";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public ThirdRailExtensionMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, ThirdRailConfig.COMMON_SPEC);
        modEventBus.addListener(this::onConfigReload);

        NeoForge.EVENT_BUS.addListener(ChunkConnectionHandler::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ChunkConnectionHandler::onServerTick);

        LOGGER.info("Initialized {} (Create: Infinite Railways - Third Rail Extension)", MOD_ID);
    }

    private void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != ThirdRailConfig.COMMON_SPEC) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            for (ServerLevel level : server.getAllLevels()) {
                try {
                    InfrastructureSavedData.load(level).wireSimulationState.onReloadConfigs();
                } catch (RuntimeException e) {
                    LOGGER.debug("Failed to refresh CEE wire simulation configs for {}: {}", level.dimension().location(), e.toString());
                }
            }
        });
    }
}
