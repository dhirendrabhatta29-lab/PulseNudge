package com.pulsenudge.mobile.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [HabitLogEntity::class], version = 1, exportSchema = false)
abstract class PulseNudgeDatabase : RoomDatabase() {
    abstract fun habitLogDao(): HabitLogDao

    companion object {
        @Volatile
        private var INSTANCE: PulseNudgeDatabase? = null

        fun getInstance(context: Context): PulseNudgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseNudgeDatabase::class.java,
                    "pulsenudge.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
