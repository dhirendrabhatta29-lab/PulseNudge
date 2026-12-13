package com.pulsenudge.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        if (isWide) {
            // LANDSCAPE 2-PANE: Filters on Left, Full-Height Scrollable Log on Right!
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Activity Log", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text("${formattedRows.size} entries \u2022 $completionRate% done", color = TextSecondary, fontSize = 12.sp)
                        }
                        Row {
                            IconButton(onClick = openManualAdd) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add", tint = AccentMint)
                            }
                            IconButton(onClick = { onExportCsv(formattedRows.map { it.entry }) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Export CSV", tint = AccentSky)
                            }
                        }
                    }

                    Text("Date Range", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedDay == filter,
                                onClick = { selectedDay = filter },
                                label = { Text(filter.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentSky.copy(alpha = 0.2f),
                                    selectedLabelColor = AccentSky
                                )
                            )
                        }
                    }

                    Text("Habit", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedHabit == null,
                            onClick = { selectedHabit = null },
                            label = { Text("All", fontSize = 11.sp) }
                        )
                        HabitType.entries.forEach { habit ->
                            FilterChip(
                                selected = selectedHabit == habit,
                                onClick = { selectedHabit = if (selectedHabit == habit) null else habit },
                                label = { Text(habit.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Right Pane: Full-height clean log list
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
            // PORTRAIT LAYOUT
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 96.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Activity Log", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                        Text(
                            text = "${formattedRows.size} entries \u2022 $completionRate% done",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Row {
                        IconButton(onClick = openManualAdd) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Manual Entry", tint = AccentMint)
                        }
                        IconButton(onClick = { onExportCsv(formattedRows.map { it.entry }) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Export CSV", tint = AccentSky)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DayFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = selectedDay == filter,
                            onClick = { selectedDay = filter },
                            label = { Text(filter.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentSky.copy(alpha = 0.2f),
                                selectedLabelColor = AccentSky
                            )
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item(key = "all") {
                        FilterChip(
                            selected = selectedHabit == null,
                            onClick = { selectedHabit = null },
                            label = { Text("All Habits", fontSize = 12.sp) }
                        )
                    }
                    items(HabitType.entries, key = { it.name }) { habit ->
                        FilterChip(
                            selected = selectedHabit == habit,
                            onClick = { selectedHabit = if (selectedHabit == habit) null else habit },
                            label = { Text(habit.label, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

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
private fun LogListCard(
    rows: List<FormattedLogRow>,
    onRowClick: (FormattedLogRow) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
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
                items(rows, key = { it.entry.id }) { item ->
                    val row = item.entry
                    val accent = Color(row.type.accentHex)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(item) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = habitIcon(row.type),
                                contentDescription = row.type.label,
                                tint = accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.type.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(item.timeStr, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Icon(
                                    imageVector = if (row.source == DeviceSource.WATCH) Icons.Rounded.Watch else Icons.Rounded.Smartphone,
                                    contentDescription = row.source.name,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                if (item.latencyStr != null) {
                                    Text(item.latencyStr, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = item.amountStr,
                                color = if (row.amount < 0) AccentRose else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.height(3.dp))
                            StatusPill(status = row.status)
                        }
                    }
                    HorizontalDivider(
                        color = Color(0x10FFFFFF),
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
            Spacer(Modifier.height(12.dp))

            Text("Habit", color = TextSecondary, fontSize = 12.sp)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                items(HabitType.entries, key = { it.name }) { h ->
                    FilterChip(
                        selected = type == h,
                        onClick = {
                            type = h
                            if (isNew) amountText = h.defaultAmount.toString()
                        },
                        label = { Text(h.label, fontSize = 12.sp) }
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
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                LogStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = {
                            Text(
                                when (st) {
                                    LogStatus.COMPLETED -> "Done"
                                    LogStatus.SNOOZED -> "Snoozed"
                                    LogStatus.DISMISSED -> "Skipped"
                                },
                                fontSize = 12.sp
                            )
                        }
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
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text(if (isNew) "Add Entry" else "Save Changes")
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun StatusPill(status: LogStatus) {
    val (bg, fg, label) = when (status) {
        LogStatus.COMPLETED -> Triple(AccentMint.copy(alpha = 0.15f), AccentMint, "Done")
        LogStatus.SNOOZED -> Triple(AccentAmber.copy(alpha = 0.15f), AccentAmber, "Snoozed")
        LogStatus.DISMISSED -> Triple(AccentRose.copy(alpha = 0.15f), AccentRose, "Skipped")
    }
    Text(
        text = label,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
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