package com.campus.rollrun.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "workout_records")
public final class WorkoutRecord {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String kind;
    public long startedAtMillis;
    public long durationSeconds;
    public long count;
    public long speed;
    @NonNull public String consume;
    @NonNull public String uuid;
    public int sportId;
    public int type;
    public int taskId;
    @NonNull public String videoPath;
    @NonNull public String uploadStatus;
    public long serverRecordId;
    @NonNull public String lastError;

    public WorkoutRecord(@NonNull String kind, long startedAtMillis, long durationSeconds) {
        this.kind = kind;
        this.startedAtMillis = startedAtMillis;
        this.durationSeconds = durationSeconds;
        this.consume = "0";
        this.uuid = "";
        this.videoPath = "";
        this.uploadStatus = "LOCAL";
        this.lastError = "";
    }
}
