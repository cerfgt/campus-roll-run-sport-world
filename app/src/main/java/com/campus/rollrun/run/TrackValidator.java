package com.campus.rollrun.run;

import java.util.ArrayList;
import java.util.List;

/** Fail-closed local legality checks; server-specific anti-abuse decisions remain server-side. */
public final class TrackValidator {
    /** Physical fallback window (m/s) when no pace-derived window is supplied. */
    public static final double PHYSICAL_MIN_SPEED = 0.3;
    public static final double PHYSICAL_MAX_SPEED = 12.5;

    public void validate(Track track, long serverTimeMillis) {
        validate(track, serverTimeMillis, PHYSICAL_MIN_SPEED, PHYSICAL_MAX_SPEED);
    }

    /**
     * Windowed legality check. minSpeed/maxSpeed are the m/s window derived from the original
     * 7.3.80 pace bounds: minSpeed=(50/3)/speedBottom (slow), maxSpeed=(50/3)/speedTop (fast).
     */
    public void validate(Track track, long serverTimeMillis, double minSpeed, double maxSpeed) {
        List<String> errors = new ArrayList<>();
        if (track == null || track.points.size() < 2) throw new IllegalArgumentException("Empty track");
        if (track.durationSeconds() <= 30) errors.add("duration<=30s");
        if (track.totalDistanceMeters() < 100) errors.add("distance<100m");
        if (Math.abs(track.startedAtMillis - serverTimeMillis) > 300_000) errors.add("start time differs from server by >5min");
        TrackPoint previous = null;
        for (TrackPoint point : track.points) {
            if (point.elapsedSeconds > 0 && (point.speed < minSpeed - 1e-9 || point.speed > maxSpeed + 1e-9)) errors.add("speed out of range at " + point.elapsedSeconds);
            if (point.elapsedSeconds > 0 && (point.cadence < 140 || point.cadence > 200)) errors.add("cadence out of range");
            if (previous != null) {
                if (point.timestampMillis - previous.timestampMillis != 5000) errors.add("non-contiguous timestamps");
                double distance = GeoPoint.distanceMeters(previous, point);
                if (distance <= 0) errors.add("duplicate point");
                if (Math.abs(distance - point.distanceMeters) > Math.max(20, point.distanceMeters * .08)) errors.add("geometry/distance mismatch");
                if (Math.abs(point.speed - previous.speed) / 5 > .35 + 1e-8) errors.add("acceleration exceeds 0.35m/s2");
                if (point.totalDistanceMeters <= previous.totalDistanceMeters) errors.add("distance not monotonic");
            }
            previous = point;
        }
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("; ", errors));
    }
}
