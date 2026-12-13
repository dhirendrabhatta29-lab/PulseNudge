package com.pulsenudge.wear.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.ScheduleConfig
import com.pulsenudge.wear.data.WearPrefs
import java.util.Calendar

object NudgeScheduler {
    const val EXTRA_HABIT_TYPE = "extra_habit_type"
    const val EXTRA_TRIGGERED_AT = "extra_triggered_at"

    fun scheduleAll(context: Context, config: ScheduleConfig) {
        if (config.enginePaused) {
            HabitType.entries.forEach { cancel(context, it) }
            return
        }
        config.habits.forEach { habit ->
            if (habit.enabled) {
                scheduleNext(context, habit, config)
            } else {
                cancel(context, habit.type)
            }
        }
    }

    fun scheduleNext(
        context: Context,
        habit: HabitConfig,
        config: ScheduleConfig,
        overrideDelayMinutes: Int? = null
    ) {
        if (config.enginePaused) {
            cancel(context, habit.type)
            return
        }
        val delayMin = (overrideDelayMinutes ?: habit.intervalMinutes).coerceAtLeast(1)
        val rawTrigger = System.currentTimeMillis() + delayMin * 60_000L
        val triggerAt = adjustForQuietHours(rawTrigger, config.quietStartHour, config.quietEndHour)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntentFor(context, habit.type, triggerAt)

        try {
            val showIntent = PendingIntent.getActivity(
                context,
                habit.type.ordinal + 200,
                Intent(context, com.pulsenudge.wear.MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                pending
            )
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }

        WearPrefs(context).setNextTriggerMs(habit.type, triggerAt)
    }

    fun cancel(context: Context, type: HabitType) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntentFor(context, type, 0L))
        WearPrefs(context).setNextTriggerMs(type, 0L)
    }

    private fun pendingIntentFor(context: Context, type: HabitType, triggerAt: Long): PendingIntent {
        val intent = Intent(context, NudgeAlarmReceiver::class.java).apply {
            putExtra(EXTRA_HABIT_TYPE, type.name)
            putExtra(EXTRA_TRIGGERED_AT, triggerAt)
        }
        return PendingIntent.getBroadcast(
            context,
            type.ordinal + 100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun adjustForQuietHours(epochMs: Long, startHour: Int, endHour: Int): Long {
        if (startHour == endHour) return epochMs
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)

        val inQuiet = if (startHour > endHour) {
            hour >= startHour || hour < endHour
        } else {
            hour in startHour until endHour
        }
        if (!inQuiet) return epochMs

        if (startHour > endHour && hour >= startHour) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        cal.set(Calendar.HOUR_OF_DAY, endHour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        return cal.timeInMillis
    }
}