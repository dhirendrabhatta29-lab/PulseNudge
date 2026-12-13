package com.pulsenudge.wear.data

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.PulseJson
import com.pulsenudge.common.SyncPaths
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString

class WearSyncManager(private val context: Context) {
    private val prefs = WearPrefs(context)

    suspend fun pushLog(entry: HabitLogEntry): Boolean {
        return try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            if (nodes.isEmpty()) {
                prefs.enqueuePendingLog(entry)
                return false
            }
            val payload = entry.toJson().toByteArray(Charsets.UTF_8)
            val msgClient = Wearable.getMessageClient(context)
            nodes.forEach { node ->
                msgClient.sendMessage(node.id, SyncPaths.LOG_EVENT, payload).await()
            }
            flushPendingIfAny()
            true
        } catch (_: Exception) {
            prefs.enqueuePendingLog(entry)
            false
        }
    }

    suspend fun flushPendingIfAny() {
        val pending = prefs.getPendingLogs()
        if (pending.isEmpty()) return
        try {
            val req = PutDataMapRequest.create(SyncPaths.BATCH_SYNC).apply {
                dataMap.putString(SyncPaths.KEY_BATCH_JSON, PulseJson.encodeToString(pending))
                dataMap.putLong(SyncPaths.KEY_TIMESTAMP, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(req).await()
            prefs.clearPendingLogs()
        } catch (_: Exception) {
            // Keep queued until phone reconnects
        }
    }
}
