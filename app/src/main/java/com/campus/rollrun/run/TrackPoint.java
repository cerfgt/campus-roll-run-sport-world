package com.campus.rollrun.run;

import java.util.Objects;

/** One five-second sample, matching the original AMapLocation-derived fields. */
public final class TrackPoint extends GeoPoint {
    public final long timestampMillis;
    public final long elapsedSeconds;
    public final double speed;
    public final double distanceMeters;
    public final double totalDistanceMeters;
    public final int cadence;
    public final int cumulativeSteps;
    public final float accuracy;
    public final float bearing;
    public final double altitude;

    TrackPoint(double lat, double lng, long timestampMillis, long elapsedSeconds, double speed, double distanceMeters,
               double totalDistanceMeters, int cadence, int cumulativeSteps, float accuracy, float bearing, double altitude) {
        super(lat, lng);
        this.timestampMillis = timestampMillis;
        this.elapsedSeconds = elapsedSeconds;
        this.speed = speed;
        this.distanceMeters = distanceMeters;
        this.totalDistanceMeters = totalDistanceMeters;
        this.cadence = cadence;
        this.cumulativeSteps = cumulativeSteps;
        this.accuracy = accuracy;
        this.bearing = bearing;
        this.altitude = altitude;
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof TrackPoint)) return false;
        TrackPoint p = (TrackPoint)o;
        return super.equals(o) && timestampMillis == p.timestampMillis && speed == p.speed && cadence == p.cadence && cumulativeSteps == p.cumulativeSteps && totalDistanceMeters == p.totalDistanceMeters;
    }
    @Override public int hashCode() { return Objects.hash(super.hashCode(), timestampMillis, speed, cadence, cumulativeSteps, totalDistanceMeters); }
}
