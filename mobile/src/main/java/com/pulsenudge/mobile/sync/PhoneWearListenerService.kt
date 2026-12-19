package com.pulsenudge.mobile.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.PulseJson
import com.pulsenudge.common.SyncPaths
import com.pulsenudge.mobile.data.HabitLogEntity
import com.pulsenudge.mobile.data.PulseNudgeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PhoneWearListenerService : WearableListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == SyncPaths.LOG_EVENT) {
            val raw = String(messageEvent.data, Charsets.UTF_8)
            val entry = HabitLogEntry.fromJson(raw) ?: return
            scope.launch {
                PulseNudgeDatabase.getInstance(applicationContext)
                    .habitLogDao()
                    .insert(HabitLogEntity.fromDomain(entry))
                HealthConnectManager(applicationContext).writeWaterLog(entry)
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val dao = PulseNudgeDatabase.getInstance(applicationContext).habitLogDao()
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == SyncPaths.BATCH_SYNC
            ) {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                val json = map.getString(SyncPaths.KEY_BATCH_JSON) ?: continue
                val entries = runCatching {
                    PulseJson.decodeFromString<List<HabitLogEntry>>(json)
                }.getOrDefault(emptyList())

                if (entries.isNotEmpty()) {
                    scope.launch {
                        dao.insertAll(entries.map { HabitLogEntity.fromDomain(it) })
                        val health = HealthConnectManager(applicationContext)
                        entries.forEach { health.writeWaterLog(it) }
                    }
                }
            }
        }
    }
}
