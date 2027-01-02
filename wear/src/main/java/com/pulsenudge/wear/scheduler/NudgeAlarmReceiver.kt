package com.pulsenudge.wear.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.pulsenudge.common.HabitType
import com.pulsenudge.wear.data.WearHaptics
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
        val now = System.currentTimeMillis()

        // Fire-time collision guard: if another nudge fired within 2 minutes, defer this one by 5m
        if (now - prefs.getLastAlarmFiredMs() < 2 * 60_000L) {
            if (habitCfg.enabled) {
                NudgeScheduler.scheduleNext(context, habitCfg, config, overrideDelayMinutes = 5)
            }
            return
        }
        prefs.setLastAlarmFiredMs(now)

        // Immediately schedule the next regular interval and heal any other dropped habits
        if (habitCfg.enabled) {
            NudgeScheduler.scheduleNext(context, habitCfg, config)
        }
        NudgeScheduler.ensureAllScheduled(context, config)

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
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            "PulseNudge Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Interval wellness reminders"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 450)
            setSound(alarmSound, audioAttrs)
        }
        nm.createNotificationChannel(channel)

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseNudge:AlarmWake")
        wl.acquire(4_000L)

        WearHaptics.playNudge(context)
        playShortAlarmTone(context)

        val doneIntent = Intent(context, NudgeActionReceiver::class.java).apply {
            action = NudgeActionReceiver.ACTION_DONE
            putExtra(NudgeScheduler.EXTRA_HABIT_TYPE, habitType.name)
            putExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, triggeredAt)
        }
        val donePending = PendingIntent.getBroadcast(
            context,
            habitType.ordinal + 700,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NudgeActionReceiver::class.java).apply {
            action = NudgeActionReceiver.ACTION_SNOOZE
            putExtra(NudgeScheduler.EXTRA_HABIT_TYPE, habitType.name)
            putExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, triggeredAt)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            habitType.ordinal + 800,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(habitType.label)
            .setContentText(habitType.shortPrompt)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(alarmSound)
            .setVibrate(longArrayOf(0, 350, 150, 350, 150, 450))
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(0, "Done", donePending)
            .addAction(0, "Snooze 10m", snoozePending)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .build()

        nm.notify(habitType.ordinal + 10, notification)
        try {
            context.startActivity(fullScreenIntent)
        } catch (_: Exception) {
            // Full-screen intent notification will handle launch
        }
    }

    companion object {
        private const val CHANNEL_ID = "pulsenudge_alerts_v2"
        @Volatile
        private var activeRingtone: Ringtone? = null

        fun playShortAlarmTone(context: Context) {
            try {
                val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                runCatching { activeRingtone?.stop() }
                val ringtone = RingtoneManager.getRingtone(context, alarmSound) ?: return
                activeRingtone = ringtone
                ringtone.audioAttributes = audioAttrs
                ringtone.play()
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching { if (ringtone.isPlaying) ringtone.stop() }
                    if (activeRingtone === ringtone) activeRingtone = null
                }, 3_500L)
            } catch (_: Exception) {
                // Ignore audio errors
            }
        }
    }
}
