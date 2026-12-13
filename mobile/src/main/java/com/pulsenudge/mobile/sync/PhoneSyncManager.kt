package com.pulsenudge.mobile.sync

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.PulseJson
import com.pulsenudge.common.ScheduleConfig
import com.pulsenudge.common.SyncPaths
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString

class PhoneSyncManager(private val context: Context) {

    suspend fun getConnectedWatchNames(): List<String> = try {
        Wearable.getNodeClient(context).connectedNodes.await().map { it.displayName }
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun pushConfigToWatch(config: ScheduleConfig): Boolean = try {
        val request = PutDataMapRequest.create(SyncPaths.CONFIG_SYNC).apply {
            dataMap.putString(SyncPaths.KEY_CONFIG_JSON, config.toJson())
            dataMap.putLong(SyncPaths.KEY_TIMESTAMP, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        Wearable.getDataClient(context).putDataItem(request).await()
        true
    } catch (_: Exception) {
        false
    }

    suspend fun pushTodayTotalsToWatch(totals: Map<HabitType, Int>): Boolean = try {
        val stringMap = totals.mapKeys { it.key.name }
        val request = PutDataMapRequest.create(SyncPaths.TOTALS_SYNC).apply {
            dataMap.putString(SyncPaths.KEY_TOTALS_JSON, PulseJson.encodeToString(stringMap))
            dataMap.putLong(SyncPaths.KEY_TIMESTAMP, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        Wearable.getDataClient(context).putDataItem(request).await()
        true
    } catch (_: Exception) {
        false
    }
}