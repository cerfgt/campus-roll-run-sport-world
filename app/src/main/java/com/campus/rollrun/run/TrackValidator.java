package com.campus.rollrun.run;

import java.util.ArrayList;
import java.util.List;

/** Fail-closed local legality checks; server-specific anti-abuse decisions remain server-side. */
public final class TrackValidator {
    public void validate(Track track, long serverTimeMillis) {
        List<String> errors = new ArrayList<>();
        if (track == null || track.points.size() < 2) throw new IllegalArgumentException("Empty track");
        if (track.durationSeconds() <= 30) errors.add("duration<=30s");
        if (track.totalDistanceMeters() < 100) errors.add("distance<100m");
        if (Math.abs(track.startedAtMillis - serverTimeMillis) > 300_000) errors.add("start time differs from server by >5min");
        TrackPoint previous = null;
        for (TrackPoint point : track.points) {
            if (point.elapsedSeconds > 0 && (point.speed < 2.11 || point.speed > 10.01)) errors.add("speed out of range at " + point.elapsedSeconds);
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
