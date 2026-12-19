package com.pulsenudge.wear.data

import android.content.Context
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.PulseJson
import com.pulsenudge.common.ScheduleConfig
import kotlinx.serialization.encodeToString
import java.time.LocalDate

enum class HapticStyle(val label: String) {
    OFF("Off"),
    SUBTLE("Subtle"),
    STRONG("Strong"),
    PULSE("Double Pulse")
}

class WearPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("pulsenudge_wear", Context.MODE_PRIVATE)

    fun getConfig(): ScheduleConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return ScheduleConfig()
        return ScheduleConfig.fromJson(raw)
    }

    fun saveConfig(config: ScheduleConfig) {
        prefs.edit().putString(KEY_CONFIG, config.toJson()).apply()
    }

    fun getHapticStyle(): HapticStyle {
        val raw = prefs.getString(KEY_HAPTIC_STYLE, HapticStyle.PULSE.name) ?: HapticStyle.PULSE.name
        return runCatching { HapticStyle.valueOf(raw) }.getOrDefault(HapticStyle.PULSE)
    }

    fun setHapticStyle(style: HapticStyle) {
        prefs.edit().putString(KEY_HAPTIC_STYLE, style.name).apply()
    }

    fun isTapHapticsEnabled(): Boolean = prefs.getBoolean(KEY_TAP_HAPTICS, true)

    fun setTapHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TAP_HAPTICS, enabled).apply()
    }

    fun getTodayTotal(type: HabitType): Int {
        ensureToday()
        return prefs.getInt("total_${type.name}", 0)
    }

    fun setTodayTotal(type: HabitType, amount: Int) {
        ensureToday()
        prefs.edit().putInt("total_${type.name}", amount.coerceAtLeast(0)).apply()
    }

    fun addTodayTotal(type: HabitType, amount: Int) {
        ensureToday()
        val updated = (getTodayTotal(type) + amount).coerceAtLeast(0)
        prefs.edit()
            .putInt("total_${type.name}", updated)
            .putString(KEY_LAST_LOGGED_HABIT, type.name)
            .apply()
    }

    fun getLastLoggedHabit(): HabitType {
        val raw = prefs.getString(KEY_LAST_LOGGED_HABIT, HabitType.WATER.name) ?: HabitType.WATER.name
        return runCatching { HabitType.valueOf(raw) }.getOrDefault(HabitType.WATER)
    }

    fun setLastLoggedHabit(type: HabitType) {
        prefs.edit().putString(KEY_LAST_LOGGED_HABIT, type.name).apply()
    }

    fun getLastAlarmFiredMs(): Long = prefs.getLong(KEY_LAST_ALARM_FIRED_MS, 0L)

    fun setLastAlarmFiredMs(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_ALARM_FIRED_MS, epochMs).apply()
    }

    fun getNextTriggerMs(type: HabitType): Long =
        prefs.getLong("next_${type.name}", 0L)

    fun setNextTriggerMs(type: HabitType, epochMs: Long) {
        prefs.edit().putLong("next_${type.name}", epochMs).apply()
    }

    fun enqueuePendingLog(entry: HabitLogEntry) {
        val current = getPendingLogs().toMutableList()
        current.add(entry)
        prefs.edit().putString(KEY_PENDING_LOGS, PulseJson.encodeToString(current)).apply()
    }

    fun getPendingLogs(): List<HabitLogEntry> {
        val raw = prefs.getString(KEY_PENDING_LOGS, null) ?: return emptyList()
        return runCatching { PulseJson.decodeFromString<List<HabitLogEntry>>(raw) }
            .getOrDefault(emptyList())
    }

    fun clearPendingLogs() {
        prefs.edit().remove(KEY_PENDING_LOGS).apply()
    }

    private fun ensureToday() {
        val today = LocalDate.now().toString()
        val stored = prefs.getString(KEY_DATE, null)
        if (stored != today) {
            val editor = prefs.edit().putString(KEY_DATE, today)
            HabitType.entries.forEach { editor.putInt("total_${it.name}", 0) }
            editor.apply()
        }
    }

    companion object {
        private const val KEY_CONFIG = "schedule_config"
        private const val KEY_PENDING_LOGS = "pending_logs"
        private const val KEY_DATE = "current_date"
        private const val KEY_HAPTIC_STYLE = "haptic_style"
        private const val KEY_TAP_HAPTICS = "tap_haptics"
        private const val KEY_LAST_LOGGED_HABIT = "last_logged_habit"
        private const val KEY_LAST_ALARM_FIRED_MS = "last_alarm_fired_ms"
    }
}