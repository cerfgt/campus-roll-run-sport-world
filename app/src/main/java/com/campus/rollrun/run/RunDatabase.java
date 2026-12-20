package com.campus.rollrun.run;

import android.content.Context;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.Database;

@Database(entities = {RunRecord.class}, version = 1)
public abstract class RunDatabase extends RoomDatabase {
    private static volatile RunDatabase instance;
    public abstract RunRecordDao runs();
    public static RunDatabase get(Context context) {
        if (instance == null) synchronized (RunDatabase.class) {
            if (instance == null) instance = Room.databaseBuilder(context.getApplicationContext(), RunDatabase.class, "runs.db").build();
        }
        return instance;
    }
}
