package net.irthirdrail.pipeline;

import com.infiniterailways.placement.OverheadWires;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.vodmordia.railwaysuntold.util.block.BlockTypeUtil;
import com.vodmordia.railwaysuntold.worldgen.integration.create.util.CreateTrackUtil;
import com.vodmordia.railwaysuntold.worldgen.network.RailNetwork;
import javax.annotation.Nullable;
import net.irthirdrail.compat.ElectroEnergeticsAdapter;
import net.irthirdrail.geometry.TrackPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Non-destructive placement & clearance guards ensuring third-rail support connectors
 * never overwrite tracks, stations, signals, overhead masts (in dual-electrification mode),
 * tunnel walls, or bridge railings.
 */
public final class StructureClearanceChecker {
    private StructureClearanceChecker() {
    }

    public static boolean isProtectedBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (ElectroEnergeticsAdapter.isConnector(state)) {
            return false; // Existing connector can always be reused idempotently
        }
        if (state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, pos) < 0.0F) {
            return true;
        }
        if (state.getBlock() instanceof ITrackBlock || CreateTrackUtil.isTrackBlock(state) || CreateTrackUtil.isGirderBlock(state)) {
            return true;
        }
        if (state.hasBlockEntity()) {
            return true;
        }
        return OverheadWires.isWirePart(state);
    }

    public static boolean isFreeForTracksideConnector(ServerLevel level, BlockPos pos) {
        if (!ElectroEnergeticsAdapter.isLoaded(level, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (ElectroEnergeticsAdapter.isConnector(state)) {
            return true;
        }
        if (isProtectedBlock(level, pos, state)) {
            return false;
        }
        boolean replaceable = state.isAir()
                || BlockTypeUtil.isAirOrLiquid(state)
                || state.canBeReplaced()
                || BlockTypeUtil.isVegetation(state);
        if (!replaceable) {
            return false;
        }
        // Never overwrite non-air station architecture blocks
        return state.isAir() || !RailNetwork.get(level).isStationBlock(pos);
    }

    /**
     * Resolves a safe trackside block position near {@code preferred}, shifting along the track tangent
     * by +/-1 block if an overhead mast or structure occupies the exact preferred cell.
     */
    @Nullable
    public static BlockPos resolveSafeTracksidePos(
            ServerLevel level,
            BlockPos preferred,
            TrackPoint tangent,
            boolean underPlatformClearance
    ) {
        if (isFreeForTracksideConnector(level, preferred)) {
            return preferred;
        }
        // Try shifting +/-1 along track tangent (crucial when dual-electrification mast occupies preferred cell)
        int tx = (int) Math.round(tangent.x());
        int tz = (int) Math.round(tangent.z());
        if (tx != 0 || tz != 0) {
            BlockPos ahead = preferred.offset(tx, 0, tz);
            if (isFreeForTracksideConnector(level, ahead)) {
                return ahead;
            }
            BlockPos behind = preferred.offset(-tx, 0, -tz);
            if (isFreeForTracksideConnector(level, behind)) {
                return behind;
            }
        }
        // On dual-sided stations where the exact 2.0-block offset hits a platform curb,
        // try stepping 1 block inward (still within rail_contact_shoe 0.5m reach if curb is at 2.0,
        // or 1 block below if air pocket exists under platform overhang).
        if (underPlatformClearance) {
            TrackPoint right = tangent.horizontalRightNormal();
            int rx = (int) Math.round(right.x());
            int rz = (int) Math.round(right.z());
            for (int sign : new int[]{-1, 1}) {
                BlockPos inward = preferred.offset(rx * sign, 0, rz * sign);
                if (isFreeForTracksideConnector(level, inward) && !isTrackAt(level, inward)) {
                    return inward;
                }
            }
        }
        return null;
    }

    /**
     * Chooses connector facing for trackside mount (normally UP on solid ground, or facing away from
     * adjacent solid deck/wall on bridges when floating beside the deck).
     */
    public static Direction resolveTracksideFacing(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos.below()).isAir()) {
            return Direction.UP;
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = level.getBlockState(pos.relative(dir));
            if (neighbor.isSolidRender(level, pos.relative(dir))) {
                return dir.getOpposite();
            }
        }
        return Direction.UP;
    }

    /**
     * Finds a safe underground or under-bridge relay block position at or below {@code target}.
     */
    @Nullable
    public static BlockPos resolveSafeRelayPos(ServerLevel level, BlockPos target) {
        if (!ElectroEnergeticsAdapter.isLoaded(level, target)) {
            return null;
        }
        for (int dy = 0; dy >= -2; dy--) {
            BlockPos cand = target.offset(0, dy, 0);
            if (cand.getY() <= level.getMinBuildHeight() + 2) {
                continue;
            }
            BlockState state = level.getBlockState(cand);
            if (ElectroEnergeticsAdapter.isConnector(state)) {
                return cand;
            }
            if (isProtectedBlock(level, cand, state)) {
                continue;
            }
            // Do not carve into visible station structure if underground soil/air is available
            if (!state.isAir() && RailNetwork.get(level).isStationBlock(cand)) {
                continue;
            }
            return cand;
        }
        return null;
    }

    public static Direction resolveRelayFacing(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos.above()).isAir()) {
            return Direction.DOWN;
        }
        return Direction.UP;
    }

    private static boolean isTrackAt(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof ITrackBlock || CreateTrackUtil.isTrackBlock(st);
    }
}
