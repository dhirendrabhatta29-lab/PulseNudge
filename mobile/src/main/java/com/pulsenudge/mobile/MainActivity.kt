package com.pulsenudge.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.health.connect.client.PermissionController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.mobile.data.HabitLogEntity
import com.pulsenudge.mobile.data.PhoneConfigStore
import com.pulsenudge.mobile.data.PulseNudgeDatabase
import com.pulsenudge.mobile.sync.HealthConnectManager
import com.pulsenudge.mobile.sync.PhoneSyncManager
import com.pulsenudge.mobile.ui.AccentSky
import com.pulsenudge.mobile.ui.ActivityLogScreen
import com.pulsenudge.mobile.ui.AmbientGradientBackdrop
import com.pulsenudge.mobile.ui.BgCanvas
import com.pulsenudge.mobile.ui.CalendarScreen
import com.pulsenudge.mobile.ui.DashboardScreen
import com.pulsenudge.mobile.ui.PulseNudgeTheme
import com.pulsenudge.mobile.ui.SettingsScreen
import com.pulsenudge.mobile.ui.SurfaceTrack
import com.pulsenudge.mobile.ui.TextPrimary
import com.pulsenudge.mobile.ui.buildCsv
import com.pulsenudge.mobile.ui.habitAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private val NavBarBg = Color(0xFF16161A)
private val NavPillActive = Color(0xFF26262E)
private val NavIconInactive = Color(0xFF6E6E77)
private val NavCapsuleShape = RoundedCornerShape(50)
private val NavItemShape = RoundedCornerShape(50)
private val RailShape = RoundedCornerShape(26.dp)
private val RailItemShape = RoundedCornerShape(16.dp)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = PulseNudgeDatabase.getInstance(this)
        val dao = db.habitLogDao()
        val configStore = PhoneConfigStore(this)
        val syncManager = PhoneSyncManager(this)
        val healthManager = HealthConnectManager(this)

        setContent {
            PulseNudgeTheme {
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }
                val pagerState = rememberPagerState(pageCount = { 4 })

                var config by remember { mutableStateOf(configStore.load()) }
                var connectedWatches by remember { mutableStateOf<List<String>>(emptyList()) }
                var syncStatus by remember { mutableStateOf<String?>(null) }
                var pendingCsv by remember { mutableStateOf<String?>(null) }
                val healthAvailable = remember { healthManager.isAvailable() }
                var healthConnected by remember { mutableStateOf(false) }
                var healthStepsToday by remember { mutableIntStateOf(0) }

                val rawLogs by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
                val domainLogs = remember(rawLogs) { rawLogs.map { it.toDomain() } }

                val healthPermLauncher = rememberLauncherForActivityResult(
                    contract = PermissionController.createRequestPermissionResultContract()
                ) { granted ->
                    scope.launch {
                        val allGranted = granted.containsAll(healthManager.requiredPermissions)
                        healthConnected = allGranted
                        if (allGranted) {
                            healthStepsToday = withContext(Dispatchers.IO) { healthManager.readTodaySteps() }
                            snackbarHostState.showSnackbar("Samsung Health synced ($healthStepsToday steps today)")
                        }
                    }
                }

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

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    scope.launch {
                        connectedWatches = syncManager.getConnectedWatchNames()
                        val granted = withContext(Dispatchers.IO) { healthManager.hasAllPermissions() }
                        healthConnected = granted
                        if (granted) {
                            healthStepsToday = withContext(Dispatchers.IO) { healthManager.readTodaySteps() }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    connectedWatches = syncManager.getConnectedWatchNames()
                    healthConnected = withContext(Dispatchers.IO) { healthManager.hasAllPermissions() }
                    if (healthConnected) {
                        healthStepsToday = withContext(Dispatchers.IO) { healthManager.readTodaySteps() }
                    }
                }

                LaunchedEffect(domainLogs, healthStepsToday) {
                    val today = LocalDate.now()
                    val zone = ZoneId.systemDefault()
                    val todayMap = HabitType.entries.associateWith { type ->
                        val logged = domainLogs.filter {
                            it.type == type &&
                                it.status == LogStatus.COMPLETED &&
                                Instant.ofEpochMilli(it.respondedAtEpochMs)
                                    .atZone(zone)
                                    .toLocalDate() == today
                        }.sumOf { it.amount }.coerceAtLeast(0)
                        if (type == HabitType.STEPS) maxOf(logged, healthStepsToday) else logged
                    }
                    withContext(Dispatchers.IO) {
                        syncManager.pushTodayTotalsToWatch(todayMap)
                    }
                }

                val isWide = LocalConfiguration.current.screenWidthDp >= 600
                val latestAccent = remember(domainLogs) {
                    domainLogs.firstOrNull { it.status == LogStatus.COMPLETED }
                        ?.let { habitAccent(it.type) }
                        ?: AccentSky
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    AmbientGradientBackdrop(accentColor = latestAccent)

                    val pagerContent: @Composable (Modifier) -> Unit = { mod ->
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = mod
                        ) { tab ->
                            when (tab) {
                                0 -> DashboardScreen(
                                    config = config,
                                    logs = domainLogs,
                                    connectedWatches = connectedWatches,
                                    externalStepsToday = healthStepsToday,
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
                                            withContext(Dispatchers.IO) {
                                                dao.insert(HabitLogEntity.fromDomain(entry))
                                                healthManager.writeWaterLog(entry)
                                            }
                                            val unitStr = entry.type.unitFor(entry.amount)
                                            val msg = if (unitStr.equals(entry.type.label, ignoreCase = true)) {
                                                "Logged +${entry.amount} $unitStr"
                                            } else {
                                                "Logged +${entry.amount} $unitStr ${entry.type.label}"
                                            }
                                            val res = snackbarHostState.showSnackbar(msg, "Undo", duration = SnackbarDuration.Short)
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) {
                                                    dao.deleteById(entry.id)
                                                    healthManager.deleteWaterLog(entry.id)
                                                }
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
                                            withContext(Dispatchers.IO) {
                                                dao.insert(HabitLogEntity.fromDomain(entry))
                                                healthManager.writeWaterLog(entry)
                                            }
                                            val res = snackbarHostState.showSnackbar(
                                                "Logged +${entry.amount} ${entry.type.unitFor(entry.amount)}",
                                                "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                withContext(Dispatchers.IO) {
                                                    dao.deleteById(entry.id)
                                                    healthManager.deleteWaterLog(entry.id)
                                                }
                                            }
                                        }
                                    }
                                )

                                2 -> ActivityLogScreen(
                                    logs = domainLogs,
                                    onSaveEntry = { updated ->
                                        scope.launch(Dispatchers.IO) {
                                            dao.insert(HabitLogEntity.fromDomain(updated))
                                            healthManager.writeWaterLog(updated)
                                        }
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
                                    healthAvailable = healthAvailable,
                                    healthConnected = healthConnected,
                                    healthStepsToday = healthStepsToday,
                                    onConnectHealth = {
                                        if (healthAvailable) {
                                            healthPermLauncher.launch(healthManager.requiredPermissions)
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("Install Health Connect from Play Store") }
                                        }
                                    },
                                    onSyncHealth = {
                                        scope.launch {
                                            healthStepsToday = withContext(Dispatchers.IO) { healthManager.readTodaySteps() }
                                            snackbarHostState.showSnackbar("Synced $healthStepsToday steps from Samsung Health")
                                        }
                                    },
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
                            IconOnlySideNavRail(
                                selectedTab = pagerState.currentPage,
                                onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                            )
                            pagerContent(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        pagerContent(Modifier.fillMaxSize().statusBarsPadding())

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(72.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0xE607070A), BgCanvas)
                                    )
                                )
                        )

                        IconOnlyBottomNavBar(
                            selectedTab = pagerState.currentPage,
                            onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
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
                            .padding(bottom = if (isWide) 16.dp else 78.dp)
                    )
                }
            }
        }
    }
}

private val NavDestinations = listOf(
    Triple(0, "Today", Icons.Rounded.Dashboard),
    Triple(1, "Calendar", Icons.Rounded.CalendarMonth),
    Triple(2, "Log", Icons.Rounded.TableChart),
    Triple(3, "Settings", Icons.Rounded.Tune)
)

@Composable
private fun IconOnlySideNavRail(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .width(58.dp)
            .clip(RailShape)
            .background(NavBarBg)
            .border(1.dp, SurfaceTrack, RailShape)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NavDestinations.forEach { (idx, label, icon) ->
            val selected = selectedTab == idx
            val pillBg by animateColorAsState(
                targetValue = if (selected) NavPillActive else Color.Transparent,
                animationSpec = tween(160),
                label = "railBg"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) TextPrimary else NavIconInactive,
                animationSpec = tween(160),
                label = "railTint"
            )

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RailItemShape)
                    .background(pillBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun IconOnlyBottomNavBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .clip(NavCapsuleShape)
            .background(NavBarBg)
            .border(1.dp, SurfaceTrack, NavCapsuleShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavDestinations.forEach { (idx, label, icon) ->
            val selected = selectedTab == idx
            val pillBg by animateColorAsState(
                targetValue = if (selected) NavPillActive else Color.Transparent,
                animationSpec = tween(160),
                label = "navPill"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) TextPrimary else NavIconInactive,
                animationSpec = tween(160),
                label = "navTint"
            )

            Box(
                modifier = Modifier
                    .size(width = 50.dp, height = 42.dp)
                    .clip(NavItemShape)
                    .background(pillBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
            }
        }
    }
}
