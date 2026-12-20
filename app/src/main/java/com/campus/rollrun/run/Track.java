package com.campus.rollrun.run;

import java.util.Collections;
import java.util.List;

public final class Track {
    public final List<TrackPoint> points;
    public final long startedAtMillis;
    public final String sessionId;

    Track(List<TrackPoint> points, long startedAtMillis, String sessionId) {
        this.points = Collections.unmodifiableList(points);
        this.startedAtMillis = startedAtMillis;
        this.sessionId = sessionId;
    }
    public double totalDistanceMeters() { return points.get(points.size() - 1).totalDistanceMeters; }
    public long durationSeconds() { return points.get(points.size() - 1).elapsedSeconds; }
    public int totalSteps() { return points.get(points.size() - 1).cumulativeSteps; }
    public int averageCadence() { return Math.round(totalSteps() * 60f / durationSeconds()); }
    /** Original UploadFormatEntity.speed = rounded(time / distance * 50 / 3, 2) * 1000. */
    public double averagePace() { return durationSeconds() / totalDistanceMeters() * 50.0 / 3.0; }
    public long stopTimeMillis() { return points.get(points.size()-1).timestampMillis; }
}
