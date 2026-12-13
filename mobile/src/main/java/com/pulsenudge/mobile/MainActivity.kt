package com.pulsenudge.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.mobile.data.HabitLogEntity
import com.pulsenudge.mobile.data.PhoneConfigStore
import com.pulsenudge.mobile.data.PulseNudgeDatabase
import com.pulsenudge.mobile.sync.PhoneSyncManager
import com.pulsenudge.mobile.ui.AccentSky
import com.pulsenudge.mobile.ui.ActivityLogScreen
import com.pulsenudge.mobile.ui.BgDeep
import com.pulsenudge.mobile.ui.BorderGlass
import com.pulsenudge.mobile.ui.BorderSpecHighlight
import com.pulsenudge.mobile.ui.CalendarScreen
import com.pulsenudge.mobile.ui.DashboardScreen
import com.pulsenudge.mobile.ui.ExpressiveBackdrop
import com.pulsenudge.mobile.ui.PulseNudgeTheme
import com.pulsenudge.mobile.ui.SettingsScreen
import com.pulsenudge.mobile.ui.SurfaceElevated
import com.pulsenudge.mobile.ui.TextSecondary
import com.pulsenudge.mobile.ui.buildCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = PulseNudgeDatabase.getInstance(this)
        val dao = db.habitLogDao()
        val configStore = PhoneConfigStore(this)
        val syncManager = PhoneSyncManager(this)

        setContent {
            PulseNudgeTheme {
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }
                var selectedTab by remember { mutableIntStateOf(0) }

                var config by remember { mutableStateOf(configStore.load()) }
                var connectedWatches by remember { mutableStateOf<List<String>>(emptyList()) }
                var syncStatus by remember { mutableStateOf<String?>(null) }
                var pendingCsv by remember { mutableStateOf<String?>(null) }

                val rawLogs by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
                val domainLogs = remember(rawLogs) { rawLogs.map { it.toDomain() } }

                val csvExportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/csv")
                ) { uri ->
                    val csv = pendingCsv ?: return@rememberLauncherForActivityResult
                    if (uri != null) {
                        scope.launch(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(csv.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    connectedWatches = syncManager.getConnectedWatchNames()
                }

                LaunchedEffect(domainLogs) {
                    val today = LocalDate.now()
                    val zone = ZoneId.systemDefault()
                    val todayMap = HabitType.entries.associateWith { type ->
                        domainLogs.filter {
                            it.type == type &&
                                it.status == LogStatus.COMPLETED &&
                                Instant.ofEpochMilli(it.respondedAtEpochMs)
                                    .atZone(zone)
                                    .toLocalDate() == today
                        }.sumOf { it.amount }.coerceAtLeast(0)
                    }
                    withContext(Dispatchers.IO) {
                        syncManager.pushTodayTotalsToWatch(todayMap)
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 600.dp

                    ExpressiveBackdrop()

                    val tabContent: @Composable (Modifier) -> Unit = { mod ->
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                fadeIn(tween(95)) togetherWith fadeOut(tween(65))
                            },
                            label = "studioTab",
                            modifier = mod
                        ) { tab ->
                            when (tab) {
                                0 -> DashboardScreen(
                                    config = config,
                                    logs = domainLogs,
                                    connectedWatches = connectedWatches,
                                    onQuickLog = { habitCfg ->
                                        val now = System.currentTimeMillis()
                                        val entry = HabitLogEntry(
                                            type = habitCfg.type,
                                            amount = habitCfg.incrementAmount,
                                            status = LogStatus.COMPLETED,
                                            source = DeviceSource.PHONE,
                                            triggeredAtEpochMs = now,
                                            respondedAtEpochMs = now
                                        )
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(entry)) }
                                            val unitStr = entry.type.unitFor(entry.amount)
                                            val msg = if (unitStr.equals(entry.type.label, ignoreCase = true)) {
                                                "Logged +${entry.amount} $unitStr"
                                            } else {
                                                "Logged +${entry.amount} $unitStr ${entry.type.label}"
                                            }
                                            val res = snackbarHostState.showSnackbar(msg, "Undo", duration = SnackbarDuration.Short)
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) { dao.deleteById(entry.id) }
                                            }
                                        }
                                    },
                                    onSubtractHabit = { habitCfg ->
                                        val today = LocalDate.now()
                                        val latest = domainLogs.firstOrNull {
                                            it.type == habitCfg.type &&
                                                it.status == LogStatus.COMPLETED &&
                                                it.amount > 0 &&
                                                Instant.ofEpochMilli(it.respondedAtEpochMs).atZone(ZoneId.systemDefault()).toLocalDate() == today
                                        } ?: return@DashboardScreen

                                        scope.launch {
                                            val remaining = latest.amount - habitCfg.incrementAmount
                                            withContext(Dispatchers.IO) {
                                                if (remaining <= 0) dao.deleteById(latest.id)
                                                else dao.insert(HabitLogEntity.fromDomain(latest.copy(amount = remaining)))
                                            }
                                            val res = snackbarHostState.showSnackbar(
                                                "Subtracted ${habitCfg.incrementAmount} ${habitCfg.type.unitFor(habitCfg.incrementAmount)}",
                                                "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(latest)) }
                                            }
                                        }
                                    },
                                    onRemoveLastEntry = { type ->
                                        val today = LocalDate.now()
                                        val latest = domainLogs.firstOrNull {
                                            it.type == type &&
                                                it.status == LogStatus.COMPLETED &&
                                                Instant.ofEpochMilli(it.respondedAtEpochMs).atZone(ZoneId.systemDefault()).toLocalDate() == today
                                        } ?: return@DashboardScreen

                                        scope.launch {
                                            withContext(Dispatchers.IO) { dao.deleteById(latest.id) }
                                            val res = snackbarHostState.showSnackbar("Removed last ${type.label} entry", "Undo", duration = SnackbarDuration.Short)
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(latest)) }
                                            }
                                        }
                                    },
                                    onToggleEngine = {
                                        val updated = config.copy(
                                            enginePaused = !config.enginePaused,
                                            updatedAtEpochMs = System.currentTimeMillis()
                                        )
                                        config = updated
                                        configStore.save(updated)
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) { syncManager.pushConfigToWatch(updated) }
                                            snackbarHostState.showSnackbar(
                                                if (updated.enginePaused)
                                                    if (ok) "Nudge Engine paused on watch" else "Paused locally (watch offline)"
                                                else
                                                    if (ok) "Nudge Engine resumed on watch" else "Resumed locally (watch offline)"
                                            )
                                        }
                                    }
                                )

                                1 -> CalendarScreen(
                                    config = config,
                                    logs = domainLogs,
                                    onLogForDate = { habitCfg, date ->
                                        val ts = if (date == LocalDate.now()) {
                                            System.currentTimeMillis()
                                        } else {
                                            date.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                                        }
                                        val entry = HabitLogEntry(
                                            type = habitCfg.type,
                                            amount = habitCfg.incrementAmount,
                                            status = LogStatus.COMPLETED,
                                            source = DeviceSource.PHONE,
                                            triggeredAtEpochMs = ts,
                                            respondedAtEpochMs = ts
                                        )
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(entry)) }
                                            val res = snackbarHostState.showSnackbar(
                                                "Logged +${entry.amount} ${entry.type.unitFor(entry.amount)}",
                                                "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) { dao.deleteById(entry.id) }
                                            }
                                        }
                                    }
                                )

                                2 -> ActivityLogScreen(
                                    logs = domainLogs,
                                    onSaveEntry = { updated ->
                                        scope.launch(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(updated)) }
                                    },
                                    onDeleteEntry = { deleted ->
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dao.deleteById(deleted.id) }
                                            val res = snackbarHostState.showSnackbar("Deleted ${deleted.type.label} entry", "Undo", duration = SnackbarDuration.Short)
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) { dao.insert(HabitLogEntity.fromDomain(deleted)) }
                                            }
                                        }
                                    },
                                    onExportCsv = { filtered ->
                                        pendingCsv = buildCsv(filtered)
                                        csvExportLauncher.launch("pulsenudge_log.csv")
                                    }
                                )

                                3 -> SettingsScreen(
                                    config = config,
                                    syncStatusMessage = syncStatus,
                                    onConfigChange = { updated ->
                                        config = updated
                                        configStore.save(updated)
                                    },
                                    onSyncNow = {
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) { syncManager.pushConfigToWatch(config) }
                                            connectedWatches = syncManager.getConnectedWatchNames()
                                            syncStatus = if (ok) "Synced to watch" else "Saved locally (watch offline)"
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .displayCutoutPadding()
                        ) {
                            FloatingSideNavRail(
                                selectedTab = selectedTab,
                                onSelect = { selectedTab = it },
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                            )
                            tabContent(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        tabContent(Modifier.fillMaxSize().statusBarsPadding())

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(112.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, BgDeep.copy(alpha = 0.94f), BgDeep)
                                    )
                                )
                        )

                        FloatingExpressiveNavBar(
                            selectedTab = selectedTab,
                            onSelect = { selectedTab = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 12.dp)
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = if (isWide) 16.dp else 82.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingSideNavRail(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        Triple(0, "Today", Icons.Rounded.Dashboard),
        Triple(1, "Calendar", Icons.Rounded.CalendarMonth),
        Triple(2, "Log", Icons.Rounded.TableChart),
        Triple(3, "Settings", Icons.Rounded.Tune)
    )

    Column(
        modifier = modifier
            .width(66.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(SurfaceElevated)
            .border(0.75.dp, BorderSpecHighlight, RoundedCornerShape(28.dp))
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items.forEach { (idx, label, icon) ->
            val selected = selectedTab == idx
            val pillBg by animateColorAsState(if (selected) AccentSky.copy(alpha = 0.2f) else Color.Transparent, label = "railBg")
            val tint by animateColorAsState(if (selected) AccentSky else TextSecondary, label = "railTint")

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(pillBg)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(3.dp))
                Text(label, color = tint, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun FloatingExpressiveNavBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        Triple(0, "Today", Icons.Rounded.Dashboard),
        Triple(1, "Calendar", Icons.Rounded.CalendarMonth),
        Triple(2, "Log", Icons.Rounded.TableChart),
        Triple(3, "Settings", Icons.Rounded.Tune)
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(SurfaceElevated)
            .border(
                0.75.dp,
                Brush.verticalGradient(listOf(BorderSpecHighlight, BorderGlass)),
                RoundedCornerShape(50)
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (idx, label, icon) ->
            val selected = selectedTab == idx
            val pillBg by animateColorAsState(if (selected) AccentSky.copy(alpha = 0.2f) else Color.Transparent, label = "navPill")
            val tint by animateColorAsState(if (selected) AccentSky else TextSecondary, label = "navTint")

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pillBg)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                    .padding(horizontal = if (selected) 15.dp else 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
                if (selected) {
                    Spacer(Modifier.width(6.dp))
                    Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}