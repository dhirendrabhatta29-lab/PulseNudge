package com.pulsenudge.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.ScheduleConfig
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    config: ScheduleConfig,
    syncStatusMessage: String?,
    onConfigChange: (ScheduleConfig) -> Unit,
    onSyncNow: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 16.dp,
                bottom = if (isWide) 24.dp else 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Settings", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                        Text(
                            text = syncStatusMessage ?: "Intervals, goals & watch sync",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Button(onClick = onSyncNow) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync")
                    }
                }
            }

            if (isWide) {
                // Landscape: Engine + Quiet Hours side-by-side
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) { EngineToggleCard(config, onConfigChange) }
                        Box(modifier = Modifier.weight(1f)) { QuietHoursCard(config, onConfigChange) }
                    }
                }
                // Landscape: 2-column grid of habit config cards
                items(config.habits.chunked(2)) { pair ->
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
                item { EngineToggleCard(config, onConfigChange) }
                item { QuietHoursCard(config, onConfigChange) }
                items(config.habits, key = { it.type.name }) { habit ->
                    HabitConfigCard(habit, config, onConfigChange)
                }
            }

            item {
                OutlinedButton(
                    onClick = { onConfigChange(ScheduleConfig()) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Reset All Intervals & Goals to Defaults")
                }
            }
        }
    }
}

@Composable
private fun EngineToggleCard(config: ScheduleConfig, onConfigChange: (ScheduleConfig) -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                    checkedThumbColor = Color(0xFF090B10),
                    checkedTrackColor = Color(0xFF38BDF8)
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
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Quiet Hours", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Pause watch nudges from ${config.quietStartHour}:00 to ${config.quietEndHour}:00",
                color = TextSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("Start Hour: ${config.quietStartHour}:00", color = TextSecondary, fontSize = 12.sp)
            Slider(
                value = config.quietStartHour.toFloat(),
                onValueChange = {
                    onConfigChange(config.copy(quietStartHour = it.roundToInt(), updatedAtEpochMs = System.currentTimeMillis()))
                },
                valueRange = 18f..23f,
                steps = 4
            )
            Text("End Hour: ${config.quietEndHour}:00", color = TextSecondary, fontSize = 12.sp)
            Slider(
                value = config.quietEndHour.toFloat(),
                onValueChange = {
                    onConfigChange(config.copy(quietEndHour = it.roundToInt(), updatedAtEpochMs = System.currentTimeMillis()))
                },
                valueRange = 4f..11f,
                steps = 6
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
    val accent = Color(habit.type.accentHex)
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

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(habit.type.label, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(habit.type.shortPrompt, color = TextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = habit.enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF090B10),
                        checkedTrackColor = accent
                    ),
                    onCheckedChange = { checked ->
                        onConfigChange(updateHabit(config, habit.copy(enabled = checked)))
                    }
                )
            }

            if (habit.enabled) {
                Spacer(Modifier.height(8.dp))
                Text("Interval: every ${habit.intervalMinutes} min", color = TextPrimary, fontSize = 12.sp)
                Slider(
                    value = habit.intervalMinutes.toFloat(),
                    onValueChange = {
                        val snapped = ((it / 5f).roundToInt() * 5).coerceAtLeast(10)
                        onConfigChange(updateHabit(config, habit.copy(intervalMinutes = snapped)))
                    },
                    valueRange = 10f..180f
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
                Spacer(Modifier.height(6.dp))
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
            Text(valueText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalIconButton(onClick = onMinus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
            }
            FilledTonalIconButton(onClick = onPlus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun updateHabit(config: ScheduleConfig, updated: HabitConfig): ScheduleConfig {
    val nextList = config.habits.map { if (it.type == updated.type) updated else it }
    return config.copy(habits = nextList, updatedAtEpochMs = System.currentTimeMillis())
}