package com.pulsenudge.mobile.sync

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Volume
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HydrationRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class)
    )

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun clientOrNull(): HealthConnectClient? =
        if (isAvailable()) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null

    suspend fun hasAllPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        return runCatching {
            client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)
        }.getOrDefault(false)
    }

    suspend fun readTodaySteps(): Int {
        val client = clientOrNull() ?: return 0
        if (!hasAllPermissions()) return 0
        return runCatching {
            val zone = ZoneId.systemDefault()
            val start = LocalDate.now().atStartOfDay(zone).toInstant()
            val end = Instant.now()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
            val total = (response[StepsRecord.COUNT_TOTAL] ?: 0L).toInt().coerceAtLeast(0)
            Log.d("PulseHealth", "readTodaySteps=$total")
            total
        }.onFailure {
            Log.e("PulseHealth", "readTodaySteps failed", it)
        }.getOrDefault(0)
    }

    suspend fun writeWaterLog(entry: HabitLogEntry) {
        if (entry.type != HabitType.WATER || entry.status != LogStatus.COMPLETED || entry.amount <= 0) return
        val client = clientOrNull() ?: return
        if (!hasAllPermissions()) return
        runCatching {
            val end = Instant.ofEpochMilli(entry.respondedAtEpochMs)
            val start = end.minusSeconds(1)
            val offset = ZoneId.systemDefault().rules.getOffset(end)
            val record = HydrationRecord(
                startTime = start,
                endTime = end,
                startZoneOffset = offset,
                endZoneOffset = offset,
                volume = Volume.milliliters(entry.amount.toDouble()),
                metadata = Metadata(clientRecordId = entry.id)
            )
            client.insertRecords(listOf(record))
            Log.d("PulseHealth", "writeWaterLog=${entry.amount}ml id=${entry.id}")
        }.onFailure {
            Log.e("PulseHealth", "writeWaterLog failed", it)
        }
    }

    suspend fun deleteWaterLog(entryId: String) {
        val client = clientOrNull() ?: return
        if (!hasAllPermissions()) return
        runCatching {
            client.deleteRecords(
                recordType = HydrationRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(entryId)
            )
        }
    }
}
