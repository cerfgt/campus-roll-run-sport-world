package com.campus.rollrun.run;

import androidx.room.*;
import androidx.lifecycle.LiveData;
import java.util.List;

@Dao public interface RunRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) void upsert(RunRecord record);
    @Query("SELECT * FROM run_records ORDER BY startedAtMillis DESC") List<RunRecord> all();
    @Query("SELECT * FROM run_records ORDER BY startedAtMillis DESC") LiveData<List<RunRecord>> observeAll();
    @Query("SELECT * FROM run_records WHERE uploadState != 'UPLOADED' ORDER BY startedAtMillis") List<RunRecord> pending();
    @Query("UPDATE run_records SET uploadState=:state, uploadMessage=:message WHERE sessionId=:sessionId") void updateState(String sessionId, String state, String message);
}
