package net.irthirdrail.pipeline;

import com.infiniterailways.placement.StationCatalog;
import com.simibubi.create.content.trains.track.ITrackBlock;
import net.irthirdrail.compat.ElectroEnergeticsAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Inspects a placed station layout to determine whether solid platforms exist on the left
 * and/or right side of a given station track.
 */
public final class StationPlatformDetector {
    public record PlatformSides(boolean onLeft, boolean onRight) {
    }

    private StationPlatformDetector() {
    }

    /**
     * Samples blocks along the station track length on both sides (offsets 2..3 blocks from track center
     * at trackY and trackY+1) relative to the travel direction from {@code trackLow} -> {@code trackHigh}.
     */
    public static PlatformSides detect(ServerLevel level, StationCatalog.Layout layout, int lateral) {
        BlockPos low = layout.trackBlock(lateral, layout.trackLow());
        BlockPos high = layout.trackBlock(lateral, layout.trackHigh());
        boolean isNS = layout.isNS();

        int alongStart = isNS ? Math.min(low.getZ(), high.getZ()) : Math.min(low.getX(), high.getX());
        int alongEnd = isNS ? Math.max(low.getZ(), high.getZ()) : Math.max(low.getX(), high.getX());
        int trackY = low.getY();

        // Travel direction low -> high:
        // If isNS (+Z, South): right normal is (-1, 0, 0) = West (-X), left normal is (+1, 0, 0) = East (+X)
        // If !isNS (+X, East): right normal is (0, 0, +1) = South (+Z), left normal is (0, 0, -1) = North (-Z)
        int rightDx = isNS ? -1 : 0;
        int rightDz = isNS ? 0 : 1;

        int leftHits = 0;
        int rightHits = 0;
        int samples = 0;

        int step = Math.max(1, (alongEnd - alongStart) / 8);
        for (int a = alongStart + 2; a <= alongEnd - 2; a += step) {
            samples++;
            int bx = isNS ? lateral : a;
            int bz = isNS ? a : lateral;

            if (hasPlatformBlock(level, bx - rightDx * 2, trackY, bz - rightDz * 2)
                    || hasPlatformBlock(level, bx - rightDx * 3, trackY, bz - rightDz * 3)) {
                leftHits++;
            }
            if (hasPlatformBlock(level, bx + rightDx * 2, trackY, bz + rightDz * 2)
                    || hasPlatformBlock(level, bx + rightDx * 3, trackY, bz + rightDz * 3)) {
                rightHits++;
            }
        }

        if (samples == 0) {
            return new PlatformSides(false, false);
        }
        int threshold = Math.max(1, samples / 3);
        return new PlatformSides(leftHits >= threshold, rightHits >= threshold);
    }

    private static boolean hasPlatformBlock(ServerLevel level, int x, int trackY, int z) {
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos p = new BlockPos(x, trackY + dy, z);
            if (!ElectroEnergeticsAdapter.isLoaded(level, p)) {
                continue;
            }
            BlockState st = level.getBlockState(p);
            if (!st.isAir()
                    && !ElectroEnergeticsAdapter.isConnector(st)
                    && !(st.getBlock() instanceof ITrackBlock)
                    && st.isSolidRender(level, p)) {
                return true;
            }
        }
        return false;
    }
}
