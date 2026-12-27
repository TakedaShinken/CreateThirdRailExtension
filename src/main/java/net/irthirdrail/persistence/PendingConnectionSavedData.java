package net.irthirdrail.persistence;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.irthirdrail.ThirdRailExtensionMod;
import net.irthirdrail.compat.ElectroEnergeticsAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

/**
 * Persistent queue of cross-chunk third-rail / bypass / feeder wire connections awaiting chunk load.
 * Survives server restarts and resolves idempotently when both endpoint chunks become loaded.
 */
public final class PendingConnectionSavedData extends SavedData {
    private static final String DATA_NAME = "infiniterailways_thirdrail_pending";
    private static final int MAX_LOADED_RETRIES = 4;

    private final Map<EdgeKey, PendingEntry> pending = new LinkedHashMap<>();

    public record EdgeKey(BlockPos a, BlockPos b, ElectroEnergeticsAdapter.WireKind kind) {
        public static EdgeKey canonical(BlockPos p1, BlockPos p2, ElectroEnergeticsAdapter.WireKind kind) {
            return p1.compareTo(p2) <= 0 ? new EdgeKey(p1.immutable(), p2.immutable(), kind) : new EdgeKey(p2.immutable(), p1.immutable(), kind);
        }
    }

    private static final class PendingEntry {
        final EdgeKey key;
        int loadedFailures;

        PendingEntry(EdgeKey key, int loadedFailures) {
            this.key = key;
            this.loadedFailures = loadedFailures;
        }
    }

    public static PendingConnectionSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(PendingConnectionSavedData::new, PendingConnectionSavedData::load),
                DATA_NAME
        );
    }

    public static void clearAll(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            PendingConnectionSavedData data = get(level);
            if (!data.pending.isEmpty()) {
                data.pending.clear();
                data.setDirty();
            }
        }
    }

    public void enqueue(BlockPos a, BlockPos b, ElectroEnergeticsAdapter.WireKind kind) {
        if (a.equals(b)) {
            return;
        }
        EdgeKey key = EdgeKey.canonical(a, b, kind);
        if (!pending.containsKey(key)) {
            pending.put(key, new PendingEntry(key, 0));
            setDirty();
        }
    }

    public int size() {
        return pending.size();
    }

    public int flushForChunk(ServerLevel level, ChunkPos loadedChunk) {
        if (pending.isEmpty()) {
            return 0;
        }
        long chunkLong = loadedChunk.toLong();
        return flushMatching(level, entry ->
                ChunkPos.asLong(entry.key.a()) == chunkLong || ChunkPos.asLong(entry.key.b()) == chunkLong);
    }

    public int flushAllLoaded(ServerLevel level) {
        if (pending.isEmpty()) {
            return 0;
        }
        return flushMatching(level, entry -> true);
    }

    private int flushMatching(ServerLevel level, java.util.function.Predicate<PendingEntry> filter) {
        int connected = 0;
        boolean dirty = false;
        Iterator<PendingEntry> it = new ArrayList<>(pending.values()).iterator();
        while (it.hasNext()) {
            PendingEntry entry = it.next();
            if (!filter.test(entry)) {
                continue;
            }
            BlockPos a = entry.key.a();
            BlockPos b = entry.key.b();
            if (!ElectroEnergeticsAdapter.isLoaded(level, a) || !ElectroEnergeticsAdapter.isLoaded(level, b)) {
                continue;
            }
            ElectroEnergeticsAdapter.ConnectResult res =
                    ElectroEnergeticsAdapter.connectSpan(level, a, b, entry.key.kind(), false);
            if (res == ElectroEnergeticsAdapter.ConnectResult.CREATED || res == ElectroEnergeticsAdapter.ConnectResult.EXISTS) {
                pending.remove(entry.key);
                dirty = true;
                if (res == ElectroEnergeticsAdapter.ConnectResult.CREATED) {
                    connected++;
                }
            } else {
                entry.loadedFailures++;
                dirty = true;
                if (entry.loadedFailures >= MAX_LOADED_RETRIES) {
                    pending.remove(entry.key);
                    ThirdRailExtensionMod.LOGGER.debug(
                            "Discarding stale pending {} connection {} <-> {} after {} loaded retries",
                            entry.key.kind(), a, b, entry.loadedFailures);
                }
            }
        }
        if (dirty) {
            setDirty();
        }
        return connected;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (PendingEntry entry : pending.values()) {
            CompoundTag item = new CompoundTag();
            item.putLong("A", entry.key.a().asLong());
            item.putLong("B", entry.key.b().asLong());
            item.putString("Kind", entry.key.kind().name());
            item.putInt("Failures", entry.loadedFailures);
            list.add(item);
        }
        tag.put("Pending", list);
        return tag;
    }

    private static PendingConnectionSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        PendingConnectionSavedData data = new PendingConnectionSavedData();
        ListTag list = tag.getList("Pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            BlockPos a = BlockPos.of(item.getLong("A"));
            BlockPos b = BlockPos.of(item.getLong("B"));
            String kindName = item.getString("Kind");
            ElectroEnergeticsAdapter.WireKind kind = ElectroEnergeticsAdapter.WireKind.IRON_RAIL;
            try {
                kind = ElectroEnergeticsAdapter.WireKind.valueOf(kindName);
            } catch (IllegalArgumentException ignored) {
            }
            int failures = item.getInt("Failures");
            EdgeKey key = EdgeKey.canonical(a, b, kind);
            data.pending.put(key, new PendingEntry(key, failures));
        }
        return data;
    }
}
