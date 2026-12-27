package net.irthirdrail.geometry;

/**
 * Pure-Java 3D point/vector for Minecraft-independent geometry computation and unit testing.
 */
public record TrackPoint(double x, double y, double z) {
    public TrackPoint add(double dx, double dy, double dz) {
        return new TrackPoint(x + dx, y + dy, z + dz);
    }

    public TrackPoint add(TrackPoint other) {
        return new TrackPoint(x + other.x, y + other.y, z + other.z);
    }

    public TrackPoint subtract(TrackPoint other) {
        return new TrackPoint(x - other.x, y - other.y, z - other.z);
    }

    public TrackPoint scale(double factor) {
        return new TrackPoint(x * factor, y * factor, z * factor);
    }

    public double lengthSquared() {
        return x * x + y * y + z * z;
    }

    public double length() {
        return Math.sqrt(lengthSquared());
    }

    public double horizontalLength() {
        return Math.hypot(x, z);
    }

    public double distanceTo(TrackPoint other) {
        return subtract(other).length();
    }

    public double horizontalDistanceTo(TrackPoint other) {
        return Math.hypot(x - other.x, z - other.z);
    }

    public TrackPoint lerp(TrackPoint other, double t) {
        return new TrackPoint(
                x + (other.x - x) * t,
                y + (other.y - y) * t,
                z + (other.z - z) * t
        );
    }

    public TrackPoint normalizeHorizontal() {
        double h = horizontalLength();
        if (h < 1.0E-9) {
            return new TrackPoint(1.0, 0.0, 0.0);
        }
        return new TrackPoint(x / h, 0.0, z / h);
    }

    /**
     * Right-hand horizontal perpendicular in Minecraft's Y-up coordinate system:
     * +X (East) -> +Z (South), +Z (South) -> -X (West), -X (West) -> -Z (North), -Z (North) -> +X (East).
     */
    public TrackPoint horizontalRightNormal() {
        TrackPoint n = normalizeHorizontal();
        return new TrackPoint(-n.z, 0.0, n.x);
    }

    public GridPos toTrackBlockPos() {
        return new GridPos(
                (int) Math.floor(x),
                (int) Math.floor(y - 0.1875 + 0.01),
                (int) Math.floor(z)
        );
    }
}
