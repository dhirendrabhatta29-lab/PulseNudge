package com.pulsenudge.mobile.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus

@Entity(tableName = "habit_logs")
data class HabitLogEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amount: Int,
    val status: String,
    val source: String,
    val triggeredAtEpochMs: Long,
    val respondedAtEpochMs: Long,
    val latencySeconds: Int
) {
    fun toDomain(): HabitLogEntry = HabitLogEntry(
        id = id,
        type = runCatching { HabitType.valueOf(type) }.getOrDefault(HabitType.WATER),
        amount = amount,
        status = runCatching { LogStatus.valueOf(status) }.getOrDefault(LogStatus.COMPLETED),
        source = runCatching { DeviceSource.valueOf(source) }.getOrDefault(DeviceSource.PHONE),
        triggeredAtEpochMs = triggeredAtEpochMs,
        respondedAtEpochMs = respondedAtEpochMs
    )

    companion object {
        fun fromDomain(entry: HabitLogEntry): HabitLogEntity = HabitLogEntity(
            id = entry.id,
            type = entry.type.name,
            amount = entry.amount,
            status = entry.status.name,
            source = entry.source.name,
            triggeredAtEpochMs = entry.triggeredAtEpochMs,
            respondedAtEpochMs = entry.respondedAtEpochMs,
            latencySeconds = entry.latencySeconds
        )
    }
}
