package com.pulsenudge.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.common.ScheduleConfig
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DayCellShape = RoundedCornerShape(12.dp)
private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun CalendarScreen(
    config: ScheduleConfig,
    logs: List<HabitLogEntry>,
    onLogForDate: (HabitConfig, LocalDate) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val today = remember { LocalDate.now() }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }

    val enabledHabits = remember(config) { config.habits.filter { it.enabled } }

    val dailyTotals = remember(logs) {
        val zone = ZoneId.systemDefault()
        val map = mutableMapOf<LocalDate, MutableMap<HabitType, Int>>()
        for (entry in logs) {
            if (entry.status != LogStatus.COMPLETED) continue
            val d = Instant.ofEpochMilli(entry.respondedAtEpochMs).atZone(zone).toLocalDate()
            val byHabit = map.getOrPut(d) { mutableMapOf() }
            byHabit[entry.type] = (byHabit[entry.type] ?: 0) + entry.amount
        }
        map
    }

    val selectedTotals = dailyTotals[selectedDate] ?: emptyMap()
    val selectedDateLabel = remember(selectedDate, today) {
        when (selectedDate) {
            today -> "Today \u2022 ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))}"
            today.minusDays(1) -> "Yesterday \u2022 ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))}"
            else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        }
    }
    val goalsMetCount = enabledHabits.count { h -> (selectedTotals[h.type] ?: 0) >= h.dailyGoal }
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1.0f).fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "chdr", contentType = "header") {
                    CalendarHeader(
                        showTodayJump = selectedDate != today || currentMonth != YearMonth.from(today),
                        onJumpToday = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentMonth = YearMonth.from(today)
                            selectedDate = today
                        }
                    )
                }
                item(key = "grid", contentType = "grid") {
                    MonthDotGridCard(
                        currentMonth = currentMonth,
                        selectedDate = selectedDate,
                        today = today,
                        enabledHabits = enabledHabits,
                        dailyTotals = dailyTotals,
                        onPrevMonth = { currentMonth = currentMonth.minusMonths(1) },
                        onNextMonth = { currentMonth = currentMonth.plusMonths(1) },
                        onSelectDate = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedDate = it
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1.0f).fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "sum", contentType = "summary") { SelectedDaySummaryCard(selectedDateLabel, goalsMetCount, enabledHabits.size) }
                items(enabledHabits, key = { it.type.name }, contentType = { "habit_row" }) { habit ->
                    HabitSegmentedCard(
                        habit = habit,
                        done = (selectedTotals[habit.type] ?: 0).coerceAtLeast(0),
                        canLog = !selectedDate.isAfter(today),
                        onLog = { onLogForDate(habit, selectedDate) }
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "chdr", contentType = "header") {
                CalendarHeader(
                    showTodayJump = selectedDate != today || currentMonth != YearMonth.from(today),
                    onJumpToday = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentMonth = YearMonth.from(today)
                        selectedDate = today
                    }
                )
            }
            item(key = "grid", contentType = "grid") {
                MonthDotGridCard(
                    currentMonth = currentMonth,
                    selectedDate = selectedDate,
                    today = today,
                    enabledHabits = enabledHabits,
                    dailyTotals = dailyTotals,
                    onPrevMonth = { currentMonth = currentMonth.minusMonths(1) },
                    onNextMonth = { currentMonth = currentMonth.plusMonths(1) },
                    onSelectDate = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedDate = it
                    }
                )
            }
            item(key = "sum", contentType = "summary") { SelectedDaySummaryCard(selectedDateLabel, goalsMetCount, enabledHabits.size) }
            items(enabledHabits, key = { it.type.name }, contentType = { "habit_row" }) { habit ->
                HabitSegmentedCard(
                    habit = habit,
                    done = (selectedTotals[habit.type] ?: 0).coerceAtLeast(0),
                    canLog = !selectedDate.isAfter(today),
                    onLog = { onLogForDate(habit, selectedDate) }
                )
            }
        }
    }
}

@Composable
private fun CalendarHeader(showTodayJump: Boolean, onJumpToday: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column {
            Text(
                text = "HISTORY",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Calendar",
                color = TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp
            )
        }
        if (showTodayJump) {
            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(ShapePill)
                    .background(SurfaceElevated)
                    .clickable(onClick = onJumpToday)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Today, null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("Today", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MonthDotGridCard(
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    enabledHabits: List<HabitConfig>,
    dailyTotals: Map<LocalDate, Map<HabitType, Int>>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val monthTitle = remember(currentMonth) {
        currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
    }
    val firstOfMonth = currentMonth.atDay(1)
    val startOffset = firstOfMonth.dayOfWeek.value % 7
    val daysInMonth = currentMonth.lengthOfMonth()
    val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
    val shownHabits = remember(enabledHabits) { enabledHabits.take(6) }

    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Month", tint = TextPrimary)
                }
                Text(monthTitle, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Month", tint = TextPrimary)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                    Text(
                        text = d,
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            val weeks = totalCells / 7
            for (w in 0 until weeks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (dow in 0 until 7) {
                        val dayNum = w * 7 + dow - startOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = currentMonth.atDay(dayNum)
                            CalendarDayDotCell(
                                dayNum = dayNum,
                                habits = shownHabits,
                                dayMap = dailyTotals[date] ?: emptyMap(),
                                isSelected = date == selectedDate,
                                isToday = date == today,
                                isFuture = date.isAfter(today),
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(0.92f))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(AccentSky, "Goal Met")
                Spacer(Modifier.width(14.dp))
                LegendDot(AccentSky.copy(alpha = 0.45f), "Partial")
                Spacer(Modifier.width(14.dp))
                LegendDot(SurfaceTrack, "Missed")
            }
        }
    }
}

@Composable
private fun CalendarDayDotCell(
    dayNum: Int,
    habits: List<HabitConfig>,
    dayMap: Map<HabitType, Int>,
    isSelected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isSelected -> TextPrimary
        isToday -> SurfaceElevated
        else -> Color.Transparent
    }
    val borderMod = if (!isSelected && isToday) {
        Modifier.border(1.dp, SurfaceTrack, DayCellShape)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .aspectRatio(0.92f)
            .clip(DayCellShape)
            .background(bgColor)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dayNum.toString(),
            color = when {
                isSelected -> BgCanvas
                isFuture -> TextMuted
                else -> TextPrimary
            },
            fontSize = 12.sp,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            style = TabularStyle
        )

        Canvas(
            modifier = Modifier
                .width(22.dp)
                .height(11.dp)
        ) {
            val radius = 2.dp.toPx()
            val spacingX = 7.dp.toPx()
            val spacingY = 6.dp.toPx()
            val startX = (size.width - spacingX * 2f) / 2f
            val startY = (size.height - spacingY) / 2f

            habits.forEachIndexed { idx, h ->
                val col = idx % 3
                val row = idx / 3
                val amt = dayMap[h.type] ?: 0
                val accent = habitAccent(h.type)
                val dotColor = when {
                    isFuture -> if (isSelected) Color(0x3309090B) else Color(0xFF1C1C22)
                    amt >= h.dailyGoal -> if (isSelected) BgCanvas else accent
                    amt > 0 -> if (isSelected) BgCanvas.copy(alpha = 0.45f) else accent.copy(alpha = 0.45f)
                    else -> if (isSelected) Color(0x2209090B) else SurfaceTrack
                }
                drawCircle(
                    color = dotColor,
                    radius = radius,
                    center = Offset(startX + col * spacingX, startY + row * spacingY)
                )
            }
        }
    }
}

@Composable
private fun SelectedDaySummaryCard(label: String, metCount: Int, totalHabits: Int) {
    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("$metCount of $totalHabits goals hit", color = TextSecondary, fontSize = 12.sp, style = TabularStyle)
            }
            val pct = if (totalHabits == 0) 0 else (metCount * 100) / totalHabits
            Text(
                text = "$pct%",
                color = if (pct == 100) AccentMint else TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                style = TabularStyle
            )
        }
    }
}

@Composable
private fun HabitSegmentedCard(
    habit: HabitConfig,
    done: Int,
    canLog: Boolean,
    onLog: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val goal = habit.dailyGoal.coerceAtLeast(1)
    val missed = (goal - done).coerceAtLeast(0)
    val pct = (done.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val accent = habitAccent(habit.type)
    val filledSegments = (pct * 10f).toInt().coerceIn(0, 10)

    PulseCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(habitIcon(habit.type), null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(habit.type.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$done / $goal ${habit.type.unit}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        style = TabularStyle
                    )
                }

                if (missed == 0) {
                    Row(
                        modifier = Modifier
                            .clip(ShapePill)
                            .background(AccentMint.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = AccentMint, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Goal Met", color = AccentMint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text(
                        text = "Missed $missed ${habit.type.unitFor(missed)}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(ShapePill)
                            .background(SurfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (canLog) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(SurfaceElevated)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLog()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Log", tint = TextPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            ) {
                val segments = 10
                val gap = 4.dp.toPx()
                val segWidth = (size.width - gap * (segments - 1)) / segments
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                for (i in 0 until segments) {
                    val x = i * (segWidth + gap)
                    drawRoundRect(
                        color = if (i < filledSegments) accent else SurfaceTrack,
                        topLeft = Offset(x, 0f),
                        size = Size(segWidth, size.height),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}
