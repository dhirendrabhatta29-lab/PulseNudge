package com.pulsenudge.mobile.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: HabitLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<HabitLogEntity>)

    @Update
    suspend fun update(log: HabitLogEntity)

    @Query("SELECT * FROM habit_logs ORDER BY respondedAtEpochMs DESC")
    fun observeAll(): Flow<List<HabitLogEntity>>

    @Query("DELETE FROM habit_logs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM habit_logs")
    suspend fun clearAll()
}