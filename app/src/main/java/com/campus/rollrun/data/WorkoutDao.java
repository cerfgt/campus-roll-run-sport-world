package com.campus.rollrun.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import java.util.List;

@Dao
public interface WorkoutDao {
    @Insert long insert(WorkoutRecord record);
    @Update void update(WorkoutRecord record);
    @Query("SELECT * FROM workout_records WHERE uuid = :uuid LIMIT 1")
    WorkoutRecord byUuid(String uuid);
    @Query("SELECT * FROM workout_records WHERE sportId = :sportId ORDER BY startedAtMillis DESC, id DESC LIMIT 1")
    LiveData<WorkoutRecord> observeLatestAiSport(int sportId);
    @Query("SELECT * FROM workout_records WHERE uploadStatus IN ('PENDING','FAILED') ORDER BY id")
    List<WorkoutRecord> pendingAiSports();

    @Query("SELECT * FROM workout_records ORDER BY startedAtMillis DESC, id DESC")
    LiveData<List<WorkoutRecord>> observeHistory();
}
