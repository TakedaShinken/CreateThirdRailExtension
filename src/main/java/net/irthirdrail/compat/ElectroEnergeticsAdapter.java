package net.irthirdrail.compat;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.connector.ConnectorBlock;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.vodmordia.railwaysuntold.worldgen.network.RailNetwork;
import net.irthirdrail.ThirdRailExtensionMod;
import net.irthirdrail.persistence.PendingConnectionSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server-side adapter for Create: Electro Energetics 1.1.4.
 * Places {@code electroenergetics:connector} support nodes and connects {@code iron_rail}
 * (third rail) and {@code heavily_insulated} (underground/bridge bypass & parallel feeder) spans.
 */
public final class ElectroEnergeticsAdapter {
    public enum WireKind {
        IRON_RAIL,
        HEAVILY_INSULATED;

        public WireType toCeeWireType() {
            return this == IRON_RAIL ? CEEWireTypes.IRON_RAIL.get() : CEEWireTypes.HEAVILY_INSULATED.get();
        }
    }

    public enum ConnectResult {
        CREATED,
        EXISTS,
        DEFERRED,
        FAILED
    }

    private ElectroEnergeticsAdapter() {
    }

    public static boolean isConnector(BlockState state) {
        return state != null && CEEBlocks.CONNECTOR.has(state);
    }

    public static boolean isLoaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    public static double maxThirdRailSpanLength() {
        try {
            int maxBus = CEEConfigs.server().maxBusWireLength.get();
            return Math.max(2.0, Math.min(7.5, maxBus - 0.5));
        } catch (RuntimeException e) {
            return 7.0;
        }
    }

    public static double maxInsulatedSpanLength() {
        try {
            int maxIns = CEEConfigs.server().maxHeavilyInsulatedWireLength.get();
            return Math.max(8.0, Math.min(24.0, maxIns - 4.0));
        } catch (RuntimeException e) {
            return 24.0;
        }
    }

    /**
     * Idempotently places a CEE connector block at {@code pos} and registers its electrical node 0.
     *
     * @return {@code true} if a connector exists and is registered at {@code pos}.
     */
    public static boolean placeSupportConnector(ServerLevel level, BlockPos pos, Direction facing, boolean protect) {
        if (!isLoaded(level, pos)) {
            return false;
        }
        BlockState existing = level.getBlockState(pos);
        if (isConnector(existing)) {
            ensureNodeRegistered(level, pos, existing);
            return true;
        }

        BlockState connectorState = CEEBlocks.CONNECTOR.get()
                .defaultBlockState()
                .setValue(ConnectorBlock.FACING, facing)
                .setValue(ConnectorBlock.STYLE, ConnectorBlock.Style.SHORT);

        level.setBlock(pos, connectorState, Block.UPDATE_ALL);
        BlockState placed = level.getBlockState(pos);
        if (!isConnector(placed)) {
            return false;
        }

        ensureNodeRegistered(level, pos, placed);
        if (protect) {
            try {
                RailNetwork.get(level).stationBlockIndex().protect(pos);
            } catch (RuntimeException ignored) {
                // Non-fatal if station block protection index is not initialized yet
            }
        }
        return true;
    }

    public static void ensureNodeRegistered(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ElectricalDeviceBlock<?> deviceBlock) {
            try {
                deviceBlock.ensureNodesExist(level, pos, state);
            } catch (RuntimeException e) {
                ThirdRailExtensionMod.LOGGER.debug("Failed to ensure CEE nodes at {}: {}", pos, e.toString());
            }
        }
    }

    public static ConnectResult connectSpan(ServerLevel level, BlockPos a, BlockPos b, WireKind kind, boolean allowDefer) {
        if (a.equals(b)) {
            return ConnectResult.FAILED;
        }
        if (!isLoaded(level, a) || !isLoaded(level, b)) {
            if (allowDefer) {
                PendingConnectionSavedData.get(level).enqueue(a, b, kind);
                return ConnectResult.DEFERRED;
            }
            return ConnectResult.FAILED;
        }

        BlockState stateA = level.getBlockState(a);
        BlockState stateB = level.getBlockState(b);
        if (!isConnector(stateA) || !isConnector(stateB)) {
            return ConnectResult.FAILED;
        }

        ensureNodeRegistered(level, a, stateA);
        ensureNodeRegistered(level, b, stateB);

        try {
            InfrastructureSavedData sd = InfrastructureSavedData.load(level);
            InWorldNode nodeA = new InWorldNode(0, a);
            InWorldNode nodeB = new InWorldNode(0, b);
            if (!sd.hasNode(nodeA) || !sd.hasNode(nodeB)) {
                return ConnectResult.FAILED;
            }
            if (sd.isConnected(nodeA, nodeB)) {
                return ConnectResult.EXISTS;
            }
            sd.connect(nodeA, nodeB, kind.toCeeWireType());
            return ConnectResult.CREATED;
        } catch (RuntimeException e) {
            ThirdRailExtensionMod.LOGGER.warn("Failed to connect {} wire {} <-> {}: {}", kind, a, b, e.toString());
            return ConnectResult.FAILED;
        }
    }

    public static boolean isConnected(ServerLevel level, BlockPos a, BlockPos b) {
        if (a.equals(b)) {
            return true;
        }
        try {
            InfrastructureSavedData sd = InfrastructureSavedData.load(level);
            return sd.isConnected(new InWorldNode(0, a), new InWorldNode(0, b));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
