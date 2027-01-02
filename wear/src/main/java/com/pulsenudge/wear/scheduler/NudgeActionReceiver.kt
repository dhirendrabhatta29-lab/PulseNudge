package com.pulsenudge.wear.scheduler

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.wear.tiles.TileService
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.wear.data.WearHaptics
import com.pulsenudge.wear.data.WearPrefs
import com.pulsenudge.wear.data.WearSyncManager
import com.pulsenudge.wear.tile.PulseNudgeTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NudgeActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typeName = intent.getStringExtra(NudgeScheduler.EXTRA_HABIT_TYPE) ?: return
        val habitType = runCatching { HabitType.valueOf(typeName) }.getOrNull() ?: return
        val triggeredAt = intent.getLongExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, System.currentTimeMillis())

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(habitType.ordinal + 10)

        val prefs = WearPrefs(context)
        val config = prefs.getConfig()
        val habitCfg = config.configFor(habitType)
        val pendingResult = goAsync()

        when (intent.action) {
            ACTION_DONE -> {
                WearHaptics.playTap(context, strong = true)
                prefs.addTodayTotal(habitType, habitCfg.incrementAmount)
                TileService.getUpdater(context).requestUpdate(PulseNudgeTileService::class.java)
                if (!config.enginePaused && habitCfg.enabled) {
                    NudgeScheduler.scheduleNext(context, habitCfg, config)
                }
                val entry = HabitLogEntry(
                    type = habitType,
                    amount = habitCfg.incrementAmount,
                    status = LogStatus.COMPLETED,
                    source = DeviceSource.WATCH,
                    triggeredAtEpochMs = triggeredAt
                )
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        WearSyncManager(context.applicationContext).pushLog(entry)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_SNOOZE -> {
                WearHaptics.playTap(context, strong = false)
                NudgeScheduler.scheduleNext(context, habitCfg, config, overrideDelayMinutes = 10)
                val entry = HabitLogEntry(
                    type = habitType,
                    amount = 0,
                    status = LogStatus.SNOOZED,
                    source = DeviceSource.WATCH,
                    triggeredAtEpochMs = triggeredAt
                )
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        WearSyncManager(context.applicationContext).pushLog(entry)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            else -> pendingResult.finish()
        }
    }

    companion object {
        const val ACTION_DONE = "com.pulsenudge.wear.ACTION_DONE"
        const val ACTION_SNOOZE = "com.pulsenudge.wear.ACTION_SNOOZE"
    }
}
