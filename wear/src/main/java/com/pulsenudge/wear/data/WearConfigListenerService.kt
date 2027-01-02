package com.pulsenudge.wear.data

import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.PulseJson
import com.pulsenudge.common.ScheduleConfig
import com.pulsenudge.common.SyncPaths
import com.pulsenudge.wear.scheduler.NudgeScheduler
import com.pulsenudge.wear.tile.PulseNudgeTileService

class WearConfigListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val prefs = WearPrefs(applicationContext)
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap

            when (path) {
                SyncPaths.CONFIG_SYNC -> {
                    val json = map.getString(SyncPaths.KEY_CONFIG_JSON) ?: continue
                    val config = ScheduleConfig.fromJson(json)
                    prefs.saveConfig(config)
                    NudgeScheduler.scheduleAll(applicationContext, config)
                }

                SyncPaths.TOTALS_SYNC -> {
                    val json = map.getString(SyncPaths.KEY_TOTALS_JSON) ?: continue
                    val parsed = runCatching {
                        PulseJson.decodeFromString<Map<String, Int>>(json)
                    }.getOrDefault(emptyMap())
                    HabitType.entries.forEach { type ->
                        prefs.setTodayTotal(type, parsed[type.name] ?: 0)
                    }
                    NudgeScheduler.ensureAllScheduled(applicationContext, prefs.getConfig())
                    TileService.getUpdater(applicationContext)
                        .requestUpdate(PulseNudgeTileService::class.java)
                }
            }
        }
    }
}