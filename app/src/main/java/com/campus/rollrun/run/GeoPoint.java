package com.campus.rollrun.run;

import java.util.Objects;

/** GCJ-02 geographic coordinate. */
public class GeoPoint {
    public final double latitude;
    public final double longitude;

    public GeoPoint(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("Invalid GCJ-02 coordinate");
        }
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public static double distanceMeters(GeoPoint a, GeoPoint b) {
        double p1 = Math.toRadians(a.latitude), p2 = Math.toRadians(b.latitude);
        double dp = p2 - p1, dl = Math.toRadians(b.longitude - a.longitude);
        double h = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * 6371008.8 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    public static double bearingDegrees(GeoPoint a, GeoPoint b) {
        double p1 = Math.toRadians(a.latitude), p2 = Math.toRadians(b.latitude), dl = Math.toRadians(b.longitude - a.longitude);
        double angle = Math.toDegrees(Math.atan2(Math.sin(dl) * Math.cos(p2), Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl)));
        return (angle + 360) % 360;
    }

    @Override public boolean equals(Object o) {
        return o instanceof GeoPoint && Double.compare(latitude, ((GeoPoint)o).latitude) == 0 && Double.compare(longitude, ((GeoPoint)o).longitude) == 0;
    }
    @Override public int hashCode() { return Objects.hash(latitude, longitude); }
    @Override public String toString() { return String.format(java.util.Locale.ROOT, "%.7f,%.7f", latitude, longitude); }
}
