package com.campus.rollrun.jumprope;

import com.campus.rollrun.data.WorkoutRecord;

/** Persistent lifecycle: local result survives process death; upload is retryable by uuid. */
public final class JumpRopeRepository {
    public interface Store {
        long insert(WorkoutRecord record);
        WorkoutRecord byUuid(String uuid);
        void update(WorkoutRecord record);
    }
    public interface Uploader {
        long upload(JumpRopePayload payload) throws Exception;
        void attachVideo(long serverId, String localVideoPath) throws Exception;
    }
    public interface Callback { void onChanged(WorkoutRecord record, String message); }

    private final Store store;
    private final Uploader uploader;

    public JumpRopeRepository(Store store, Uploader uploader) {
        this.store = store;
        this.uploader = uploader;
    }

    public WorkoutRecord finish(JumpRopePayload payload, String videoPath) {
        WorkoutRecord record = new WorkoutRecord(payload.sportName, payload.scoreDate,
                Math.max(1L, payload.timeConsume / 1_000L));
        record.count = payload.score;
        record.speed = payload.speed;
        record.consume = payload.consume;
        record.uuid = payload.uuid;
        record.sportId = payload.sportId;
        record.type = payload.type;
        record.taskId = payload.taskId;
        record.videoPath = videoPath == null ? "" : videoPath;
        record.uploadStatus = "PENDING";
        record.id = store.insert(record);
        return record;
    }

    public void upload(String uuid, Callback callback) {
        WorkoutRecord record = store.byUuid(uuid);
        if (record == null) throw new IllegalArgumentException("record not found");
        if ("UPLOADED".equals(record.uploadStatus)) {
            callback.onChanged(record, "已上传");
            return;
        }
        record.uploadStatus = "UPLOADING";
        store.update(record);
        callback.onChanged(record, "上传中");
        try {
            JumpRopePayload payload = JumpRopePayload.fromRecord(record);
            record.serverRecordId = uploader.upload(payload);
            if (!record.videoPath.isEmpty()) uploader.attachVideo(record.serverRecordId, record.videoPath);
            record.uploadStatus = "UPLOADED";
            record.lastError = "";
            store.update(record);
            callback.onChanged(record, "上传成功 · 服务端ID " + record.serverRecordId);
        } catch (Exception e) {
            record.uploadStatus = "FAILED";
            record.lastError = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage());
            store.update(record);
            callback.onChanged(record, "上传失败，可重试 · " + record.lastError);
        }
    }
}
