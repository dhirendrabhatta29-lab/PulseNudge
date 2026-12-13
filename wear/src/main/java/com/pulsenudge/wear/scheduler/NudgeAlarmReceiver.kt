package com.pulsenudge.wear.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.pulsenudge.common.HabitType
import com.pulsenudge.wear.data.WearPrefs
import com.pulsenudge.wear.ui.NudgeActivity

class NudgeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val typeName = intent.getStringExtra(NudgeScheduler.EXTRA_HABIT_TYPE) ?: return
        val habitType = runCatching { HabitType.valueOf(typeName) }.getOrNull() ?: return
        val triggeredAt = intent.getLongExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, System.currentTimeMillis())

        val prefs = WearPrefs(context)
        val config = prefs.getConfig()
        val habitCfg = config.configFor(habitType)

        // Immediately schedule the next regular interval
        if (habitCfg.enabled) {
            NudgeScheduler.scheduleNext(context, habitCfg, config)
        }

        val fullScreenIntent = Intent(context, NudgeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NudgeScheduler.EXTRA_HABIT_TYPE, habitType.name)
            putExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, triggeredAt)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            habitType.ordinal + 500,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "PulseNudge Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Interval wellness reminders"
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseNudge:AlarmWake")
        wl.acquire(5_000L)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(habitType.label)
            .setContentText(habitType.shortPrompt)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .build()

        nm.notify(habitType.ordinal + 10, notification)
    }

    companion object {
        private const val CHANNEL_ID = "pulsenudge_alerts"
    }
}
