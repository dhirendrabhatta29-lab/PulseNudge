package com.pulsenudge.mobile.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.common.PulseFormat
import com.pulsenudge.common.ScheduleConfig
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

private data class DashboardSnapshot(
    val todayTotals: Map<HabitType, Int>,
    val todayCount: Int,
    val streakDays: Int,
    val avgLatency: Int,
    val last7Days: List<Pair<LocalDate, Int>>
)

@Composable
fun DashboardScreen(
    config: ScheduleConfig,
    logs: List<HabitLogEntry>,
    connectedWatches: List<String>,
    externalStepsToday: Int = 0,
    onQuickLog: (HabitConfig) -> Unit,
    onSubtractHabit: (HabitConfig) -> Unit,
    onRemoveLastEntry: (HabitType) -> Unit,
    onToggleEngine: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val dateKicker = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)).uppercase(Locale.US)
    }

    val snapshot = remember(logs, today, externalStepsToday) {
        val zone = ZoneId.systemDefault()
        val totals = mutableMapOf<HabitType, Int>()
        val activeDates = mutableSetOf<LocalDate>()
        val countsByDay = mutableMapOf<LocalDate, Int>()
        var todayCount = 0
        var latencySum = 0
        var latencyCount = 0

        for (entry in logs) {
            if (entry.status != LogStatus.COMPLETED) continue
            val d = Instant.ofEpochMilli(entry.respondedAtEpochMs).atZone(zone).toLocalDate()
            activeDates.add(d)
            countsByDay[d] = (countsByDay[d] ?: 0) + 1
            if (d == today) {
                todayCount++
                totals[entry.type] = (totals[entry.type] ?: 0) + entry.amount
                if (entry.latencySeconds > 0) {
                    latencySum += entry.latencySeconds
                    latencyCount++
                }
            }
        }

        if (externalStepsToday > 0) {
            totals[HabitType.STEPS] = maxOf(totals[HabitType.STEPS] ?: 0, externalStepsToday)
        }

        var streak = 0
        var cursor = today
        while (cursor in activeDates) {
            streak++
            cursor = cursor.minusDays(1)
        }

        val week = (6 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            day to (countsByDay[day] ?: 0)
        }

        DashboardSnapshot(
            todayTotals = totals,
            todayCount = todayCount,
            streakDays = streak,
            avgLatency = if (latencyCount == 0) 0 else latencySum / latencyCount,
            last7Days = week
        )
    }

    val enabledHabits = remember(config) { config.habits.filter { it.enabled } }
    val habitPairs = remember(enabledHabits) { enabledHabits.chunked(2) }
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "hdr", contentType = "header") { DashboardHeader(dateKicker, connectedWatches, config.enginePaused, onToggleEngine) }
                item(key = "hero", contentType = "hero") { HeroSummaryCard(config, snapshot, onToggleEngine) }
                item(key = "week", contentType = "chart") { WeeklyBarChartCard(snapshot.last7Days, today) }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1.05f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = habitPairs,
                    key = { pair -> pair.joinToString("_") { it.type.name } },
                    contentType = { "habit_pair" }
                ) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { habit ->
                            HabitMatteTile(
                                habit = habit,
                                currentTotal = (snapshot.todayTotals[habit.type] ?: 0).coerceAtLeast(0),
                                onQuickLog = onQuickLog,
                                onSubtractHabit = onSubtractHabit,
                                onRemoveLastEntry = onRemoveLastEntry,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "hdr", contentType = "header") { DashboardHeader(dateKicker, connectedWatches, config.enginePaused, onToggleEngine) }
            item(key = "hero", contentType = "hero") { HeroSummaryCard(config, snapshot, onToggleEngine) }

            item(key = "section_habits", contentType = "section") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick Log",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Text(
                        text = "${snapshot.todayCount} today",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        style = TabularStyle
                    )
                }
            }

            items(
                items = habitPairs,
                key = { pair -> pair.joinToString("_") { it.type.name } },
                contentType = { "habit_pair" }
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { habit ->
                        HabitMatteTile(
                            habit = habit,
                            currentTotal = (snapshot.todayTotals[habit.type] ?: 0).coerceAtLeast(0),
                            onQuickLog = onQuickLog,
                            onSubtractHabit = onSubtractHabit,
                            onRemoveLastEntry = onRemoveLastEntry,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            item(key = "week", contentType = "chart") { WeeklyBarChartCard(snapshot.last7Days, today) }
        }
    }
}

@Composable
private fun DashboardHeader(
    dateKicker: String,
    connectedWatches: List<String>,
    enginePaused: Boolean,
    onToggleEngine: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateKicker,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Today",
                color = TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp
            )
        }

        Spacer(Modifier.width(12.dp))

        val isConnected = connectedWatches.isNotEmpty()
        val watchLabel = if (isConnected) {
            connectedWatches.first().replace(Regex("\\s*\\([^)]*\\)$"), "").trim()
        } else {
            "Watch Offline"
        }

        Row(
            modifier = Modifier
                .padding(bottom = 3.dp)
                .clip(ShapePill)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleEngine()
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (enginePaused) AccentAmber else AccentMint)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = watchLabel,
                color = if (isConnected) TextPrimary else TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                softWrap = false,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroSummaryCard(
    config: ScheduleConfig,
    snapshot: DashboardSnapshot,
    onToggleEngine: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val waterCfg = config.configFor(HabitType.WATER)
    val stepsCfg = config.configFor(HabitType.STEPS)
    val standCfg = config.configFor(HabitType.STAND)

    val waterVal = (snapshot.todayTotals[HabitType.WATER] ?: 0).coerceAtLeast(0)
    val stepsVal = (snapshot.todayTotals[HabitType.STEPS] ?: 0).coerceAtLeast(0)
    val standVal = (snapshot.todayTotals[HabitType.STAND] ?: 0).coerceAtLeast(0)

    val waterPct = (waterVal.toFloat() / waterCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val stepsPct = (stepsVal.toFloat() / stepsCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val standPct = (standVal.toFloat() / standCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val overallPct = (((waterPct + stepsPct + standPct) / 3f) * 100f).toInt()

    val animWater by animateFloatAsState(waterPct, tween(420, easing = FastOutSlowInEasing), label = "pw")
    val animSteps by animateFloatAsState(stepsPct, tween(420, easing = FastOutSlowInEasing), label = "pst")
    val animStand by animateFloatAsState(standPct, tween(420, easing = FastOutSlowInEasing), label = "psd")

    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 7.5.dp.toPx()
                        val gap = 4.dp.toPx()
                        val baseDiameter = size.minDimension - strokeW
                        val cx = size.width / 2f
                        val cy = size.height / 2f

                        fun drawCenteredRing(ringIndex: Int, progress: Float, color: Color) {
                            val diam = (baseDiameter - ringIndex * 2f * (strokeW + gap)).coerceAtLeast(8.dp.toPx())
                            val radius = diam / 2f
                            val topLeft = Offset(cx - radius, cy - radius)
                            val arcSize = Size(diam, diam)

                            drawArc(
                                color = SurfaceTrack,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                            if (progress > 0f) {
                                drawArc(
                                    color = color,
                                    startAngle = -90f,
                                    sweepAngle = (progress * 360f).coerceAtLeast(8f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )
                            }
                        }

                        drawCenteredRing(0, animWater, AccentSky)
                        drawCenteredRing(1, animSteps, AccentMint)
                        drawCenteredRing(2, animStand, AccentAmber)
                    }
                    Text(
                        text = "$overallPct%",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularStyle
                    )
                }

                Spacer(Modifier.width(20.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RingLegendRow("Water", "$waterVal / ${waterCfg.dailyGoal} ml", AccentSky)
                    RingLegendRow("Steps", "$stepsVal / ${stepsCfg.dailyGoal}", AccentMint)
                    RingLegendRow("Stand", "$standVal / ${standCfg.dailyGoal} min", AccentAmber)
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = DividerHairline)
            Spacer(Modifier.height(12.dp))

            val enabledHabits = remember(config) { config.habits.filter { it.enabled } }
            val metCount = enabledHabits.count { h -> (snapshot.todayTotals[h.type] ?: 0) >= h.dailyGoal }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = if (metCount == enabledHabits.size && enabledHabits.isNotEmpty()) AccentMint else TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("$metCount / ${enabledHabits.size} goals", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = AccentRose, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${snapshot.streakDays}d", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, null, tint = AccentSky, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(PulseFormat.latency(snapshot.avgLatency), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitMatteTile(
    habit: HabitConfig,
    currentTotal: Int,
    onQuickLog: (HabitConfig) -> Unit,
    onSubtractHabit: (HabitConfig) -> Unit,
    onRemoveLastEntry: (HabitType) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val progress = (currentTotal.toFloat() / habit.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val accent = habitAccent(habit.type)
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        PulseCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onQuickLog(habit)
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuExpanded = true
            }
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = habitIcon(habit.type),
                        contentDescription = habit.type.label,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (currentTotal >= habit.dailyGoal) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Goal Met",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "${habit.intervalMinutes}m",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = habit.type.label,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "$currentTotal / ${habit.dailyGoal}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        style = TabularStyle
                    )
                    Text(
                        text = "+${habit.incrementAmount}",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularStyle
                    )
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(ShapePill)
                        .background(SurfaceTrack)
                ) {
                    if (progress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(ShapePill)
                                .background(accent)
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = SurfaceElevated
        ) {
            DropdownMenuItem(
                text = { Text("Add +${habit.incrementAmount} ${habit.type.unitFor(habit.incrementAmount)}", color = TextPrimary) },
                leadingIcon = { Icon(Icons.Rounded.Add, null, tint = accent) },
                onClick = {
                    menuExpanded = false
                    onQuickLog(habit)
                }
            )
            DropdownMenuItem(
                text = { Text("Subtract -${habit.incrementAmount} ${habit.type.unitFor(habit.incrementAmount)}", color = AccentRose) },
                leadingIcon = { Icon(Icons.Rounded.Remove, null, tint = AccentRose) },
                enabled = currentTotal > 0,
                onClick = {
                    menuExpanded = false
                    onSubtractHabit(habit)
                }
            )
            DropdownMenuItem(
                text = { Text("Remove Last Entry", color = AccentAmber) },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = AccentAmber) },
                enabled = currentTotal > 0,
                onClick = {
                    menuExpanded = false
                    onRemoveLastEntry(habit.type)
                }
            )
        }
    }
}

@Composable
private fun WeeklyBarChartCard(last7Days: List<Pair<LocalDate, Int>>, today: LocalDate) {
    val maxCount = (last7Days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Weekly Activity", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("${last7Days.sumOf { it.second }} logged", color = TextSecondary, fontSize = 12.sp, style = TabularStyle)
            }
            Spacer(Modifier.height(16.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                val barCount = last7Days.size
                val slotW = size.width / barCount
                val barW = slotW * 0.34f
                last7Days.forEachIndexed { idx, (day, count) ->
                    val ratio = if (count == 0) 0.10f else (count.toFloat() / maxCount.toFloat()).coerceIn(0.20f, 1f)
                    val barH = size.height * ratio
                    val x = idx * slotW + (slotW - barW) / 2f
                    val y = size.height - barH
                    val isToday = day == today
                    drawRoundRect(
                        color = if (isToday) TextPrimary else SurfaceTrack,
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                last7Days.forEach { (day, _) ->
                    val isToday = day == today
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = day.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, Locale.US),
                            color = if (isToday) TextPrimary else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RingLegendRow(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = TabularStyle)
        }
    }
}
