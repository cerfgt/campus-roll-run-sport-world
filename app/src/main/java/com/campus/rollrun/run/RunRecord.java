package com.campus.rollrun.run;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "run_records")
public final class RunRecord {
    @PrimaryKey @NonNull public String sessionId;
    public long startedAtMillis;
    public long stopTimeMillis;
    public double distanceMeters;
    public long durationSeconds;
    public int totalSteps;
    @NonNull public String trackJson;
    @NonNull public String payloadJson;
    @NonNull public String uploadState;
    public String uploadMessage;
    public RunRecord(@NonNull String sessionId, long startedAtMillis, long stopTimeMillis, double distanceMeters,
                     long durationSeconds, int totalSteps, @NonNull String trackJson, @NonNull String payloadJson,
                     @NonNull String uploadState, String uploadMessage) {
        this.sessionId = sessionId; this.startedAtMillis = startedAtMillis; this.stopTimeMillis = stopTimeMillis;
        this.distanceMeters = distanceMeters; this.durationSeconds = durationSeconds; this.totalSteps = totalSteps;
        this.trackJson = trackJson; this.payloadJson = payloadJson; this.uploadState = uploadState; this.uploadMessage = uploadMessage;
    }
}
