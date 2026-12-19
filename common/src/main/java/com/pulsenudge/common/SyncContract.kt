package com.pulsenudge.common

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

object SyncPaths {
    const val LOG_EVENT = "/pulsenudge/log_event"
    const val CONFIG_SYNC = "/pulsenudge/config"
    const val BATCH_SYNC = "/pulsenudge/batch_logs"
    const val TOTALS_SYNC = "/pulsenudge/totals_sync"
    const val KEY_CONFIG_JSON = "config_json"
    const val KEY_BATCH_JSON = "batch_json"
    const val KEY_TOTALS_JSON = "totals_json"
    const val KEY_TIMESTAMP = "updated_ts"
}

val PulseJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
enum class HabitType(
    val label: String,
    val shortPrompt: String,
    val unit: String,
    val singularUnit: String,
    val defaultAmount: Int,
    val defaultIntervalMinutes: Int,
    val defaultDailyGoal: Int,
    val accentHex: Long,
    val priority: Int,
    val defaultInitialOffsetMinutes: Int
) {
    WATER("Water", "Drink Water", "ml", "ml", 250, 45, 2500, 0xFF60B8FF, 1, 5),
    STAND("Stand", "Stand & Stretch", "min", "min", 2, 60, 12, 0xFFF7C664, 3, 15),
    STEPS("Steps", "Take Steps", "steps", "step", 150, 75, 6000, 0xFF5CE1A6, 5, 22),
    EYE_REST("Eye Rest", "20-20-20 Eye Rest", "breaks", "break", 1, 20, 16, 0xFFB89CFF, 2, 0),
    POSTURE("Posture", "Posture Check", "checks", "check", 1, 50, 10, 0xFFFF7E96, 4, 10),
    STRETCH("Stretch", "Neck & Wrist Stretch", "min", "min", 3, 110, 12, 0xFF56D8C8, 6, 30);

    fun unitFor(amount: Int): String = if (kotlin.math.abs(amount) == 1) singularUnit else unit
}

object PulseFormat {
    fun latency(seconds: Int): String = when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }

    fun countdown(remainingSec: Long): String = when {
        remainingSec >= 3600L -> {
            val h = remainingSec / 3600L
            val m = (remainingSec % 3600L) / 60L
            "${h}h ${m}m"
        }
        else -> {
            val m = remainingSec / 60L
            val s = remainingSec % 60L
            String.format(java.util.Locale.US, "%02d:%02d", m, s)
        }
    }
}

@Serializable
enum class LogStatus { COMPLETED, SNOOZED, DISMISSED }

@Serializable
enum class DeviceSource { WATCH, PHONE }

@Serializable
data class HabitConfig(
    val type: HabitType,
    val enabled: Boolean = true,
    val intervalMinutes: Int = type.defaultIntervalMinutes,
    val dailyGoal: Int = type.defaultDailyGoal,
    val incrementAmount: Int = type.defaultAmount
)

@Serializable
data class ScheduleConfig(
    val habits: List<HabitConfig> = HabitType.entries.map { HabitConfig(it) },
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val enginePaused: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun configFor(type: HabitType): HabitConfig =
        habits.firstOrNull { it.type == type } ?: HabitConfig(type)

    fun toJson(): String = PulseJson.encodeToString(this)

    companion object {
        fun fromJson(raw: String): ScheduleConfig =
            runCatching { PulseJson.decodeFromString<ScheduleConfig>(raw) }
                .getOrElse { ScheduleConfig() }
    }
}

@Serializable
data class HabitLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val type: HabitType,
    val amount: Int,
    val status: LogStatus,
    val source: DeviceSource,
    val triggeredAtEpochMs: Long,
    val respondedAtEpochMs: Long = System.currentTimeMillis()
) {
    val latencySeconds: Int
        get() = ((respondedAtEpochMs - triggeredAtEpochMs).coerceAtLeast(0L) / 1000L).toInt()

    fun toJson(): String = PulseJson.encodeToString(this)

    companion object {
        fun fromJson(raw: String): HabitLogEntry? =
            runCatching { PulseJson.decodeFromString<HabitLogEntry>(raw) }.getOrNull()
    }
}