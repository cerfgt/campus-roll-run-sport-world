package com.campus.rollrun.data;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {WorkoutRecord.class}, version = 2, exportSchema = true)
public abstract class WorkoutDatabase extends RoomDatabase {
    private static WorkoutDatabase instance;

    public abstract WorkoutDao workoutDao();

    public static synchronized WorkoutDatabase get(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(context.getApplicationContext(), WorkoutDatabase.class, "workouts.db")
                    .fallbackToDestructiveMigration()
                    .build();
        }
        return instance;
    }
}
