package com.campus.rollrun.ui;

import androidx.annotation.NonNull;
import com.campus.rollrun.data.WorkoutRecord;
import com.campus.rollrun.run.RunRecord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable list projection shared by the running and jump-rope Room stores. */
public final class HistoryEntry {
    @NonNull public final String id;
    @NonNull public final String kind;
    @NonNull public final String status;
    public final long startedAtMillis;
    public final long durationSeconds;
    public final long count;
    public final double distanceMeters;
    public final int totalSteps;

    private HistoryEntry(@NonNull String id, @NonNull String kind, @NonNull String status,
                         long startedAtMillis, long durationSeconds, long count,
                         double distanceMeters, int totalSteps) {
        this.id = id;
        this.kind = kind;
        this.status = status;
        this.startedAtMillis = startedAtMillis;
        this.durationSeconds = durationSeconds;
        this.count = count;
        this.distanceMeters = distanceMeters;
        this.totalSteps = totalSteps;
    }

    public static List<HistoryEntry> merge(List<RunRecord> runs, List<WorkoutRecord> workouts) {
        ArrayList<HistoryEntry> result = new ArrayList<>();
        if (runs != null) for (RunRecord run : runs) {
            result.add(new HistoryEntry(run.sessionId, "OUTDOOR RUN", run.uploadState,
                    run.startedAtMillis, run.durationSeconds, 0, run.distanceMeters, run.totalSteps));
        }
        if (workouts != null) for (WorkoutRecord workout : workouts) {
            result.add(new HistoryEntry("rope-" + workout.id, workout.kind, workout.uploadStatus,
                    workout.startedAtMillis, workout.durationSeconds, workout.count, 0, 0));
        }
        result.sort((a, b) -> Long.compare(b.startedAtMillis, a.startedAtMillis));
        return Collections.unmodifiableList(result);
    }
}
