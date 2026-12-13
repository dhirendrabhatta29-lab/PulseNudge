package com.pulsenudge.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.common.PulseFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

private enum class DayFilter(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    WEEK("7 Days"),
    ALL("All")
}

private data class FormattedLogRow(
    val entry: HabitLogEntry,
    val timeStr: String,
    val amountStr: String,
    val latencyStr: String?
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityLogScreen(
    logs: List<HabitLogEntry>,
    onSaveEntry: (HabitLogEntry) -> Unit,
    onDeleteEntry: (HabitLogEntry) -> Unit,
    onExportCsv: (List<HabitLogEntry>) -> Unit
) {
    var selectedDay by remember { mutableStateOf(DayFilter.TODAY) }
    var selectedHabit by remember { mutableStateOf<HabitType?>(null) }
    var editingEntry by remember { mutableStateOf<HabitLogEntry?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm") }

    val formattedRows = remember(logs, selectedDay, selectedHabit, today) {
        val zone = ZoneId.systemDefault()
        logs.mapNotNull { entry ->
            val zdt = Instant.ofEpochMilli(entry.respondedAtEpochMs).atZone(zone)
            val entryDate = zdt.toLocalDate()
            val matchesDay = when (selectedDay) {
                DayFilter.TODAY -> entryDate == today
                DayFilter.YESTERDAY -> entryDate == today.minusDays(1)
                DayFilter.WEEK -> !entryDate.isBefore(today.minusDays(6))
                DayFilter.ALL -> true
            }
            if (!matchesDay || (selectedHabit != null && entry.type != selectedHabit)) return@mapNotNull null

            val timeStr = if (selectedDay == DayFilter.TODAY) timeFmt.format(zdt) else dateFmt.format(zdt)
            val amountStr = when {
                entry.amount > 0 -> "+${entry.amount} ${entry.type.unitFor(entry.amount)}"
                entry.amount < 0 -> "${entry.amount} ${entry.type.unitFor(entry.amount)}"
                else -> "\u2014"
            }
            val latStr = if (entry.latencySeconds > 0) PulseFormat.latency(entry.latencySeconds) else null
            FormattedLogRow(entry, timeStr, amountStr, latStr)
        }
    }

    val completionRate = remember(formattedRows) {
        if (formattedRows.isEmpty()) 0
        else (formattedRows.count { it.entry.status == LogStatus.COMPLETED } * 100) / formattedRows.size
    }

    val openManualAdd: () -> Unit = {
        val now = System.currentTimeMillis()
        val t = selectedHabit ?: HabitType.WATER
        isCreatingNew = true
        editingEntry = HabitLogEntry(
            type = t,
            amount = t.defaultAmount,
            status = LogStatus.COMPLETED,
            source = DeviceSource.PHONE,
            triggeredAtEpochMs = now,
            respondedAtEpochMs = now
        )
    }

    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text("ENTRIES", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("Activity Log", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                        Text("${formattedRows.size} entries \u2022 $completionRate% done", color = TextSecondary, fontSize = 12.sp, style = TabularStyle)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeaderIconButton(Icons.Rounded.Add, "Add Manual Entry", openManualAdd)
                        HeaderIconButton(Icons.Rounded.Download, "Export CSV") {
                            onExportCsv(formattedRows.map { it.entry })
                        }
                    }
                }

                Text("DATE RANGE", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DayFilter.entries.forEach { filter ->
                        MattePill(
                            label = filter.label,
                            selected = selectedDay == filter,
                            onClick = { selectedDay = filter }
                        )
                    }
                }

                Text("HABIT", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MattePill(
                        label = "All",
                        selected = selectedHabit == null,
                        onClick = { selectedHabit = null }
                    )
                    HabitType.entries.forEach { habit ->
                        MattePill(
                            label = habit.label,
                            selected = selectedHabit == habit,
                            onClick = { selectedHabit = if (selectedHabit == habit) null else habit }
                        )
                    }
                }
            }

            LogListCard(
                rows = formattedRows,
                onRowClick = { row ->
                    isCreatingNew = false
                    editingEntry = row.entry
                },
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 92.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "${formattedRows.size} ENTRIES \u2022 $completionRate% DONE",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                        style = TabularStyle
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Activity Log",
                        color = TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp
                    )
                }
                Row(
                    modifier = Modifier.padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeaderIconButton(Icons.Rounded.Add, "Add Manual Entry", openManualAdd)
                    HeaderIconButton(Icons.Rounded.Download, "Export CSV") {
                        onExportCsv(formattedRows.map { it.entry })
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DayFilter.entries, key = { it.name }) { filter ->
                    MattePill(
                        label = filter.label,
                        selected = selectedDay == filter,
                        onClick = { selectedDay = filter }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "all") {
                    MattePill(
                        label = "All Habits",
                        selected = selectedHabit == null,
                        onClick = { selectedHabit = null }
                    )
                }
                items(HabitType.entries, key = { it.name }) { habit ->
                    MattePill(
                        label = habit.label,
                        selected = selectedHabit == habit,
                        onClick = { selectedHabit = if (selectedHabit == habit) null else habit }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            LogListCard(
                rows = formattedRows,
                onRowClick = { row ->
                    isCreatingNew = false
                    editingEntry = row.entry
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    val activeEntry = editingEntry
    if (activeEntry != null) {
        EditLogBottomSheet(
            entry = activeEntry,
            isNew = isCreatingNew,
            onDismiss = { editingEntry = null },
            onSave = { updated ->
                onSaveEntry(updated)
                editingEntry = null
            },
            onDelete = { toDelete ->
                onDeleteEntry(toDelete)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun HeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(SurfaceCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = TextPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MattePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(ShapePill)
            .background(if (selected) TextPrimary else SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) BgCanvas else TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun LogListCard(
    rows: List<FormattedLogRow>,
    onRowClick: (FormattedLogRow) -> Unit,
    modifier: Modifier = Modifier
) {
    PulseCard(modifier = modifier) {
        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No entries for this filter yet.", color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(rows, key = { it.entry.id }, contentType = { "log_row" }) { item ->
                    val row = item.entry
                    val accent = habitAccent(row.type)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(item) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = habitIcon(row.type),
                            contentDescription = row.type.label,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.type.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(item.timeStr, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = TabularStyle)
                                Icon(
                                    imageVector = if (row.source == DeviceSource.WATCH) Icons.Rounded.Watch else Icons.Rounded.Smartphone,
                                    contentDescription = row.source.name,
                                    tint = TextMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                if (item.latencyStr != null) {
                                    Text(item.latencyStr, color = TextMuted, fontSize = 11.sp, style = TabularStyle)
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = item.amountStr,
                                color = if (row.amount < 0) AccentRose else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                style = TabularStyle
                            )
                            Spacer(Modifier.height(4.dp))
                            StatusPill(status = row.status)
                        }
                    }
                    HorizontalDivider(
                        color = DividerHairline,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditLogBottomSheet(
    entry: HabitLogEntry,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (HabitLogEntry) -> Unit,
    onDelete: (HabitLogEntry) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(entry.id) { mutableStateOf(entry.type) }
    var amountText by remember(entry.id) { mutableStateOf(entry.amount.toString()) }
    var status by remember(entry.id) { mutableStateOf(entry.status) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (isNew) "Add Manual Entry" else "Edit Entry",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))

            Text("Habit", color = TextSecondary, fontSize = 12.sp)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(HabitType.entries, key = { it.name }) { h ->
                    MattePill(
                        label = h.label,
                        selected = type == h,
                        onClick = {
                            type = h
                            if (isNew) amountText = h.defaultAmount.toString()
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Amount (${type.unit})", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val step = when (type) {
                    HabitType.WATER -> 50
                    HabitType.STEPS -> 50
                    else -> 1
                }
                OutlinedButton(onClick = {
                    val cur = amountText.toIntOrNull() ?: 0
                    amountText = (cur - step).coerceAtLeast(0).toString()
                }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val cur = amountText.toIntOrNull() ?: 0
                    amountText = (cur + step).toString()
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase")
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Status", color = TextSecondary, fontSize = 12.sp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                LogStatus.entries.forEach { st ->
                    MattePill(
                        label = when (st) {
                            LogStatus.COMPLETED -> "Done"
                            LogStatus.SNOOZED -> "Snoozed"
                            LogStatus.DISMISSED -> "Skipped"
                        },
                        selected = status == st,
                        onClick = { status = st }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isNew) {
                    OutlinedButton(
                        onClick = { onDelete(entry) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRose),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
                Button(
                    onClick = {
                        val parsed = amountText.toIntOrNull() ?: 0
                        onSave(
                            entry.copy(
                                type = type,
                                amount = if (status == LogStatus.COMPLETED) parsed else 0,
                                status = status
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = BgCanvas),
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text(if (isNew) "Add Entry" else "Save Changes", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun StatusPill(status: LogStatus) {
    val (bg, fg, label) = when (status) {
        LogStatus.COMPLETED -> Triple(AccentMint.copy(alpha = 0.14f), AccentMint, "Done")
        LogStatus.SNOOZED -> Triple(AccentAmber.copy(alpha = 0.14f), AccentAmber, "Snoozed")
        LogStatus.DISMISSED -> Triple(AccentRose.copy(alpha = 0.14f), AccentRose, "Skipped")
    }
    Text(
        text = label,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(ShapePill)
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

fun buildCsv(entries: List<HabitLogEntry>): String {
    val fmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    val header = "timestamp,habit,amount,unit,status,source,latency_sec\n"
    val body = entries.joinToString("\n") { e ->
        val ts = fmt.format(Instant.ofEpochMilli(e.respondedAtEpochMs).atZone(ZoneId.systemDefault()))
        "$ts,${e.type.label},${e.amount},${e.type.unit},${e.status.name},${e.source.name},${e.latencySeconds}"
    }
    return header + body
}
