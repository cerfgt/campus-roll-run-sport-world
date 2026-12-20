package com.campus.runner.data;

/** 本地训练记录（纯 POJO；宿主工程可用 Room/注解包装持久化）。 */
public final class WorkoutRecord {
    public long id;
    public String kind;
    public long startedAtMillis;
    public long durationSeconds;
    public long count;
    public long speed;
    public String consume;
    public String uuid;
    public int sportId;
    public int type;
    public int taskId;
    public String videoPath;
    public String uploadStatus;
    public long serverRecordId;
    public String lastError;

    public WorkoutRecord(String kind, long startedAtMillis, long durationSeconds) {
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
