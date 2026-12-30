package com.pulsenudge.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.ScheduleConfig
import kotlin.math.roundToInt

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun SettingsScreen(
    config: ScheduleConfig,
    syncStatusMessage: String?,
    healthAvailable: Boolean = false,
    healthConnected: Boolean = false,
    healthStepsToday: Int = 0,
    onConnectHealth: () -> Unit = {},
    onSyncHealth: () -> Unit = {},
    onConfigChange: (ScheduleConfig) -> Unit,
    onSyncNow: () -> Unit
) {
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 16.dp,
            bottom = if (isWide) 24.dp else 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "hdr", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (syncStatusMessage ?: "INTERVALS & SYNC").uppercase(),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Settings",
                        color = TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp
                    )
                }
                Button(
                    onClick = onSyncNow,
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgCanvas),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }

        if (isWide) {
            item(key = "top_pair", contentType = "top_pair") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) { EngineToggleCard(config, onConfigChange) }
                    Box(modifier = Modifier.weight(1f)) { QuietHoursCard(config, onConfigChange) }
                }
            }
            items(
                items = config.habits.chunked(2),
                key = { pair -> pair.joinToString("_") { it.type.name } },
                contentType = { "habit_pair" }
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { habit ->
                        Box(modifier = Modifier.weight(1f)) {
                            HabitConfigCard(habit, config, onConfigChange)
                        }
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            item(key = "engine", contentType = "engine") { EngineToggleCard(config, onConfigChange) }
            item(key = "health", contentType = "health") {
                SamsungHealthCard(
                    available = healthAvailable,
                    connected = healthConnected,
                    stepsToday = healthStepsToday,
                    onConnect = onConnectHealth,
                    onSync = onSyncHealth
                )
            }
            item(key = "quiet", contentType = "quiet") { QuietHoursCard(config, onConfigChange) }
            items(config.habits, key = { it.type.name }, contentType = { "habit_cfg" }) { habit ->
                HabitConfigCard(habit, config, onConfigChange)
            }
        }

        item(key = "reset", contentType = "reset") {
            OutlinedButton(
                onClick = { onConfigChange(ScheduleConfig()) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset All Intervals & Goals to Defaults")
            }
        }
    }
}

@Composable
private fun SamsungHealthCard(
    available: Boolean,
    connected: Boolean,
    stepsToday: Int,
    onConnect: () -> Unit,
    onSync: () -> Unit
) {
    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Samsung Health Sync", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        !available -> "Health Connect not available on this device"
                        connected -> "Connected \u2022 $stepsToday steps today"
                        else -> "Sync Water & Steps via Health Connect"
                    },
                    color = if (connected) AccentMint else TextSecondary,
                    fontSize = 12.sp,
                    style = TabularStyle
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Reads Steps from Health Connect \u2022 Writes Water to Health Connect (watch nudges stay independent)",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = if (connected) onSync else onConnect,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (connected) SurfaceElevated else TextPrimary,
                    contentColor = if (connected) TextPrimary else BgCanvas
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (connected) "Sync" else "Connect",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EngineToggleCard(config: ScheduleConfig, onConfigChange: (ScheduleConfig) -> Unit) {
    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Nudge Engine", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (config.enginePaused) "All scheduled watch nudges paused" else "Scheduled nudges active on watch",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = !config.enginePaused,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BgCanvas,
                    checkedTrackColor = AccentMint,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = SurfaceTrack
                ),
                onCheckedChange = { active ->
                    onConfigChange(config.copy(enginePaused = !active, updatedAtEpochMs = System.currentTimeMillis()))
                }
            )
        }
    }
}

@Composable
private fun QuietHoursCard(config: ScheduleConfig, onConfigChange: (ScheduleConfig) -> Unit) {
    var startHour by remember(config.quietStartHour) { mutableFloatStateOf(config.quietStartHour.toFloat()) }
    var endHour by remember(config.quietEndHour) { mutableFloatStateOf(config.quietEndHour.toFloat()) }

    val sliderColors = SliderDefaults.colors(
        thumbColor = TextPrimary,
        activeTrackColor = AccentSky,
        inactiveTrackColor = SurfaceTrack
    )

    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Quiet Hours", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Pause watch nudges from ${startHour.roundToInt()}:00 to ${endHour.roundToInt()}:00",
                color = TextSecondary,
                fontSize = 12.sp,
                style = TabularStyle
            )
            Spacer(Modifier.height(10.dp))
            Text("Start Hour: ${startHour.roundToInt()}:00", color = TextSecondary, fontSize = 12.sp, style = TabularStyle)
            Slider(
                value = startHour,
                onValueChange = { startHour = it },
                onValueChangeFinished = {
                    onConfigChange(config.copy(quietStartHour = startHour.roundToInt(), updatedAtEpochMs = System.currentTimeMillis()))
                },
                valueRange = 18f..23f,
                steps = 4,
                colors = sliderColors
            )
            Text("End Hour: ${endHour.roundToInt()}:00", color = TextSecondary, fontSize = 12.sp, style = TabularStyle)
            Slider(
                value = endHour,
                onValueChange = { endHour = it },
                onValueChangeFinished = {
                    onConfigChange(config.copy(quietEndHour = endHour.roundToInt(), updatedAtEpochMs = System.currentTimeMillis()))
                },
                valueRange = 4f..11f,
                steps = 6,
                colors = sliderColors
            )
        }
    }
}

@Composable
private fun HabitConfigCard(
    habit: HabitConfig,
    config: ScheduleConfig,
    onConfigChange: (ScheduleConfig) -> Unit
) {
    val accent = habitAccent(habit.type)
    var sliderMinutes by remember(habit.intervalMinutes) { mutableFloatStateOf(habit.intervalMinutes.toFloat()) }
    val snappedPreview = ((sliderMinutes / 5f).roundToInt() * 5).coerceAtLeast(10)

    val goalStep = when (habit.type) {
        HabitType.WATER -> 250
        HabitType.STEPS -> 500
        else -> 2
    }
    val incStep = when (habit.type) {
        HabitType.WATER -> 50
        HabitType.STEPS -> 50
        else -> 1
    }

    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(habitIcon(habit.type), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(habit.type.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(habit.type.shortPrompt, color = TextSecondary, fontSize = 12.sp)
                    }
                }
                Switch(
                    checked = habit.enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgCanvas,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceTrack
                    ),
                    onCheckedChange = { checked ->
                        onConfigChange(updateHabit(config, habit.copy(enabled = checked)))
                    }
                )
            }

            if (habit.enabled) {
                Spacer(Modifier.height(10.dp))
                Text("Interval: every $snappedPreview min", color = TextPrimary, fontSize = 12.sp, style = TabularStyle)
                Slider(
                    value = sliderMinutes,
                    onValueChange = { sliderMinutes = it },
                    onValueChangeFinished = {
                        val snapped = ((sliderMinutes / 5f).roundToInt() * 5).coerceAtLeast(10)
                        sliderMinutes = snapped.toFloat()
                        onConfigChange(updateHabit(config, habit.copy(intervalMinutes = snapped)))
                    },
                    valueRange = 10f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = accent,
                        inactiveTrackColor = SurfaceTrack
                    )
                )

                StepperRow(
                    label = "Daily Goal",
                    valueText = "${habit.dailyGoal} ${habit.type.unit}",
                    onMinus = {
                        onConfigChange(updateHabit(config, habit.copy(dailyGoal = (habit.dailyGoal - goalStep).coerceAtLeast(goalStep))))
                    },
                    onPlus = {
                        onConfigChange(updateHabit(config, habit.copy(dailyGoal = habit.dailyGoal + goalStep)))
                    }
                )
                Spacer(Modifier.height(8.dp))
                StepperRow(
                    label = "Per-Log Increment",
                    valueText = "+${habit.incrementAmount} ${habit.type.unitFor(habit.incrementAmount)}",
                    onMinus = {
                        onConfigChange(updateHabit(config, habit.copy(incrementAmount = (habit.incrementAmount - incStep).coerceAtLeast(incStep))))
                    },
                    onPlus = {
                        onConfigChange(updateHabit(config, habit.copy(incrementAmount = habit.incrementAmount + incStep)))
                    }
                )
            }
        }
    }
}

@Composable
private fun StepperRow(label: String, valueText: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, color = TextSecondary, fontSize = 11.sp)
            Text(valueText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun updateHabit(config: ScheduleConfig, updated: HabitConfig): ScheduleConfig {
    val nextList = config.habits.map { if (it.type == updated.type) updated else it }
    return config.copy(habits = nextList, updatedAtEpochMs = System.currentTimeMillis())
}
