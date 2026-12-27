package net.irthirdrail.persistence;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Listens for chunk loads and periodic server ticks to resolve deferred cross-chunk third-rail connections.
 */
public final class ChunkConnectionHandler {
    private static final int FLUSH_INTERVAL_TICKS = 40;

    private ChunkConnectionHandler() {
    }

    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PendingConnectionSavedData.get(level).flushForChunk(level, event.getChunk().getPos());
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % FLUSH_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            PendingConnectionSavedData data = PendingConnectionSavedData.get(level);
            if (data.size() > 0) {
                data.flushAllLoaded(level);
            }
        }
    }
}
