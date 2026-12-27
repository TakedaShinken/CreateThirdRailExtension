package net.irthirdrail.geometry;

/**
 * Pure-Java integer block coordinate matching Minecraft BlockPos semantics.
 */
public record GridPos(int x, int y, int z) {
    public GridPos offset(int dx, int dy, int dz) {
        return new GridPos(x + dx, y + dy, z + dz);
    }

    public TrackPoint center() {
        return new TrackPoint(x + 0.5, y + 0.5, z + 0.5);
    }

    public double centerDistanceTo(GridPos other) {
        return center().distanceTo(other.center());
    }
}
