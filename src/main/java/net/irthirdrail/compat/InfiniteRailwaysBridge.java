package net.irthirdrail.compat;

import com.infiniterailways.graph.LineTier;
import com.infiniterailways.placement.ChunkTrackPlacer;
import com.infiniterailways.placement.OverheadWires;
import com.infiniterailways.placement.SegmentTrackPlacer;
import com.infiniterailways.terrain.RoutePathfinder;
import com.vodmordia.railwaysuntold.worldgen.backend.BezierSegmentData;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.irthirdrail.ThirdRailExtensionMod;
import net.irthirdrail.geometry.TrackPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Isolated reflection bridge for package-private metadata inside Create: Infinite Railways 0.3.1.
 * All reflection handles are resolved once and cached.
 */
public final class InfiniteRailwaysBridge {
    private static volatile boolean initialized = false;
    private static Field segmentTiersField;
    private static Method segKeyMethod;
    private static Method laidStartMethod;
    private static Method laidEndMethod;
    private static Method laidSamplesMethod;
    private static Method forTracksAroundMethod;

    private InfiniteRailwaysBridge() {
    }

    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (InfiniteRailwaysBridge.class) {
            if (initialized) {
                return;
            }
            try {
                segmentTiersField = OverheadWires.class.getDeclaredField("SEGMENT_TIERS");
                segmentTiersField.setAccessible(true);

                segKeyMethod = ChunkTrackPlacer.class.getDeclaredMethod("segKey", RoutePathfinder.Waypoint.class, RoutePathfinder.Waypoint.class);
                segKeyMethod.setAccessible(true);

                Class<?> laidClass = Class.forName("com.infiniterailways.placement.SegmentTrackPlacer$Laid");
                laidStartMethod = laidClass.getDeclaredMethod("start");
                laidStartMethod.setAccessible(true);
                laidEndMethod = laidClass.getDeclaredMethod("end");
                laidEndMethod.setAccessible(true);
                laidSamplesMethod = laidClass.getDeclaredMethod("samples");
                laidSamplesMethod.setAccessible(true);

                Class<?> segKeyClass = Class.forName("com.infiniterailways.placement.ChunkTrackPlacer$SegmentKey");
                forTracksAroundMethod = SegmentTrackPlacer.class.getDeclaredMethod(
                        "forTracksAround",
                        ServerLevel.class,
                        segKeyClass,
                        double.class,
                        double.class,
                        double.class,
                        double.class,
                        BiConsumer.class
                );
                forTracksAroundMethod.setAccessible(true);
            } catch (ReflectiveOperationException e) {
                ThirdRailExtensionMod.LOGGER.error("Failed to bind Create: Infinite Railways 0.3.1 internals: {}", e.toString());
            }
            initialized = true;
        }
    }

    @Nullable
    public static Object segmentKey(RoutePathfinder.Waypoint p0, RoutePathfinder.Waypoint p1) {
        ensureInit();
        if (segKeyMethod == null || p0 == null || p1 == null) {
            return null;
        }
        try {
            return segKeyMethod.invoke(null, p0, p1);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Set<LineTier> segmentTiers(RoutePathfinder.Waypoint p0, RoutePathfinder.Waypoint p1) {
        ensureInit();
        if (segmentTiersField == null) {
            return Set.of(LineTier.MAIN);
        }
        try {
            Object key = segmentKey(p0, p1);
            if (key == null) {
                return Set.of(LineTier.MAIN);
            }
            Map<Object, Set<LineTier>> map = (Map<Object, Set<LineTier>>) segmentTiersField.get(null);
            Set<LineTier> tiers = map == null ? null : map.get(key);
            return (tiers == null || tiers.isEmpty()) ? Set.of(LineTier.MAIN) : Set.copyOf(tiers);
        } catch (ReflectiveOperationException e) {
            return Set.of(LineTier.MAIN);
        }
    }

    @SuppressWarnings("unchecked")
    public static List<TrackPoint> extractCenterline(Object laidTrack) {
        ensureInit();
        if (laidTrack == null || laidStartMethod == null || laidEndMethod == null || laidSamplesMethod == null) {
            return List.of();
        }
        try {
            BlockPos start = (BlockPos) laidStartMethod.invoke(laidTrack);
            BlockPos end = (BlockPos) laidEndMethod.invoke(laidTrack);
            List<BezierSegmentData> samples = (List<BezierSegmentData>) laidSamplesMethod.invoke(laidTrack);

            Vec3 origin = Vec3.atLowerCornerOf(start);
            List<TrackPoint> out = new ArrayList<>((samples == null ? 0 : samples.size()) + 2);
            out.add(new TrackPoint(start.getX() + 0.5, start.getY() + 0.1875, start.getZ() + 0.5));
            if (samples != null) {
                for (BezierSegmentData s : samples) {
                    Vec3 p = s.position().add(origin);
                    out.add(new TrackPoint(p.x, p.y, p.z));
                }
            }
            out.add(new TrackPoint(end.getX() + 0.5, end.getY() + 0.1875, end.getZ() + 0.5));
            return out;
        } catch (ReflectiveOperationException e) {
            ThirdRailExtensionMod.LOGGER.warn("Failed to extract centerline from SegmentTrackPlacer.Laid: {}", e.toString());
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    public static List<List<TrackPoint>> nearbyTrackCenterlines(
            ServerLevel level,
            @Nullable Object ownSegKey,
            double minX,
            double maxX,
            double minZ,
            double maxZ
    ) {
        ensureInit();
        if (forTracksAroundMethod == null) {
            return List.of();
        }
        List<List<TrackPoint>> result = new ArrayList<>();
        try {
            BiConsumer<Object, List<Vec3>> collector = (key, vecs) -> {
                if (vecs != null && vecs.size() >= 2) {
                    List<TrackPoint> pts = new ArrayList<>(vecs.size());
                    for (Vec3 v : vecs) {
                        pts.add(new TrackPoint(v.x, v.y, v.z));
                    }
                    result.add(pts);
                }
            };
            forTracksAroundMethod.invoke(null, level, ownSegKey, minX, maxX, minZ, maxZ, collector);
        } catch (ReflectiveOperationException e) {
            ThirdRailExtensionMod.LOGGER.debug("forTracksAround lookup failed: {}", e.toString());
        }
        return result;
    }
}
