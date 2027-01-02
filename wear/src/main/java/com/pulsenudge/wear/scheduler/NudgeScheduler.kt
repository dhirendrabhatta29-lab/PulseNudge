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
import kotlin.math.abs

object NudgeScheduler {
    const val EXTRA_HABIT_TYPE = "extra_habit_type"
    const val EXTRA_TRIGGERED_AT = "extra_triggered_at"
    private const val MIN_GAP_MS = 5 * 60_000L

    fun scheduleAll(context: Context, config: ScheduleConfig) {
        if (config.enginePaused) {
            HabitType.entries.forEach { cancel(context, it) }
            return
        }
        val prefs = WearPrefs(context)
        config.habits.filter { !it.enabled }.forEach { cancel(context, it.type) }

        val enabledSorted = config.habits
            .filter { it.enabled }
            .sortedBy { it.type.priority }

        // Clear stale timestamps first so collision resolution starts clean
        enabledSorted.forEach { prefs.setNextTriggerMs(it.type, 0L) }

        enabledSorted.forEach { habit ->
            val initialDelay = (habit.intervalMinutes + habit.type.defaultInitialOffsetMinutes).coerceAtLeast(1)
            scheduleNext(context, habit, config, overrideDelayMinutes = initialDelay)
        }
    }

    fun ensureAllScheduled(context: Context, config: ScheduleConfig) {
        if (config.enginePaused) {
            HabitType.entries.forEach { cancel(context, it) }
            return
        }
        val prefs = WearPrefs(context)
        val now = System.currentTimeMillis()
        val maxFutureMs = now + 24L * 60L * 60_000L

        config.habits.filter { !it.enabled }.forEach { cancel(context, it.type) }

        config.habits
            .filter { it.enabled }
            .sortedBy { it.type.priority }
            .forEach { habit ->
                val next = prefs.getNextTriggerMs(habit.type)
                if (next <= now || next > maxFutureMs) {
                    scheduleNext(context, habit, config)
                }
            }
    }

    fun scheduleNext(
        context: Context,
        habit: HabitConfig,
        config: ScheduleConfig,
        overrideDelayMinutes: Int? = null,
        isRescheduleFromCollision: Boolean = false
    ) {
        if (config.enginePaused || !habit.enabled) {
            cancel(context, habit.type)
            return
        }
        val delayMin = (overrideDelayMinutes ?: habit.intervalMinutes).coerceAtLeast(1)
        val rawTrigger = System.currentTimeMillis() + delayMin * 60_000L
        scheduleAtEpoch(context, habit, config, rawTrigger, isRescheduleFromCollision)
    }

    private fun scheduleAtEpoch(
        context: Context,
        habit: HabitConfig,
        config: ScheduleConfig,
        rawTriggerMs: Long,
        isRescheduleFromCollision: Boolean = false
    ) {
        val prefs = WearPrefs(context)
        val now = System.currentTimeMillis()
        var candidate = adjustForQuietHours(rawTriggerMs, config.quietStartHour, config.quietEndHour)
        val others = config.habits.filter { it.enabled && it.type != habit.type }

        for (attempt in 0 until 12) {
            val conflict = others.firstOrNull { other ->
                val otherMs = prefs.getNextTriggerMs(other.type)
                otherMs > now && abs(candidate - otherMs) < MIN_GAP_MS
            } ?: break

            val otherMs = prefs.getNextTriggerMs(conflict.type)
            if (habit.type.priority < conflict.type.priority && !isRescheduleFromCollision) {
                // Higher priority habit keeps its slot and defers the lower-priority one by MIN_GAP_MS
                commitAlarm(context, prefs, habit.type, candidate)
                scheduleAtEpoch(
                    context = context,
                    habit = conflict,
                    config = config,
                    rawTriggerMs = candidate + MIN_GAP_MS,
                    isRescheduleFromCollision = true
                )
                return
            } else {
                candidate = adjustForQuietHours(otherMs + MIN_GAP_MS, config.quietStartHour, config.quietEndHour)
            }
        }

        commitAlarm(context, prefs, habit.type, candidate)
    }

    private fun commitAlarm(context: Context, prefs: WearPrefs, type: HabitType, triggerAt: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntentFor(context, type, triggerAt)

        try {
            val showIntent = PendingIntent.getActivity(
                context,
                type.ordinal + 200,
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

        prefs.setNextTriggerMs(type, triggerAt)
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
