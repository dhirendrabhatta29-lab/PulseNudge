package com.pulsenudge.wear

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.ExperimentalWearFoundationApi
import androidx.wear.compose.foundation.rememberActiveFocusRequester
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.ScalingLazyColumn
import androidx.wear.compose.material.ScalingLazyListState
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.items
import androidx.wear.compose.material.rememberScalingLazyListState
import androidx.wear.tiles.TileService
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitConfig
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.common.PulseFormat
import com.pulsenudge.common.ScheduleConfig
import com.pulsenudge.wear.data.HapticStyle
import com.pulsenudge.wear.data.WearHaptics
import com.pulsenudge.wear.data.WearPrefs
import com.pulsenudge.wear.data.WearSyncManager
import com.pulsenudge.wear.scheduler.NudgeScheduler
import com.pulsenudge.wear.tile.PulseNudgeTileService
import com.pulsenudge.wear.ui.NudgeActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

private val MatteCardBg = Color(0xCC141418)
private val MatteOrbBg = Color(0xCC18181D)
private val MatteTrack = Color(0xFF26262E)
private val TextInk = Color(0xFFF5F5F7)
private val TextMuted = Color(0xFFA1A1AA)
private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")
private val PillShape = RoundedCornerShape(50)
private val RowShape = RoundedCornerShape(22.dp)
private val OrbShape = RoundedCornerShape(18.dp)

class MainActivity : ComponentActivity() {
    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { /* handled gracefully */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val perms = buildList {
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionsLauncher.launch(perms.toTypedArray())

        val prefs = WearPrefs(this)
        val syncManager = WearSyncManager(this)
        val initialConfig = prefs.getConfig()

        if (!initialConfig.enginePaused &&
            initialConfig.habits.any { it.enabled && prefs.getNextTriggerMs(it.type) == 0L }
        ) {
            NudgeScheduler.scheduleAll(this, initialConfig)
        }

        setContent {
            MaterialTheme {
                WearPagerRoot(
                    prefs = prefs,
                    onQuickLog = { type, amount ->
                        prefs.addTodayTotal(type, amount)
                        TileService.getUpdater(this).requestUpdate(PulseNudgeTileService::class.java)
                        val now = System.currentTimeMillis()
                        val entry = HabitLogEntry(
                            type = type,
                            amount = amount,
                            status = LogStatus.COMPLETED,
                            source = DeviceSource.WATCH,
                            triggeredAtEpochMs = now,
                            respondedAtEpochMs = now,
                        )
                        val cfg = prefs.getConfig()
                        if (!cfg.enginePaused) {
                            NudgeScheduler.scheduleNext(this, cfg.configFor(type), cfg)
                        }
                        syncManager.pushLog(entry)
                    },
                    onToggleEngine = { paused ->
                        val updated = prefs.getConfig().copy(
                            enginePaused = paused,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                        prefs.saveConfig(updated)
                        NudgeScheduler.scheduleAll(this, updated)
                        updated
                    },
                    onFlushSync = {
                        syncManager.flushPendingIfAny()
                    },
                    onTestNudge = { type ->
                        val intent = Intent(this, NudgeActivity::class.java).apply {
                            putExtra(NudgeScheduler.EXTRA_HABIT_TYPE, type.name)
                            putExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, System.currentTimeMillis())
                        }
                        startActivity(intent)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = WearPrefs(this)
        NudgeScheduler.ensureAllScheduled(this, prefs.getConfig())
    }
}

@Composable
private fun WearPagerRoot(
    prefs: WearPrefs,
    onQuickLog: suspend (HabitType, Int) -> Unit,
    onToggleEngine: (Boolean) -> ScheduleConfig,
    onFlushSync: suspend () -> Unit,
    onTestNudge: (HabitType) -> Unit,
) {
    val pageCount = 5
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val rootFocusRequester = remember { FocusRequester() }

    val habitsListState = rememberScalingLazyListState()
    val settingsListState = rememberScalingLazyListState()

    var config by remember { mutableStateOf(prefs.getConfig()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var selectedUpNextIndex by remember { mutableIntStateOf(0) }
    var rotaryAccumPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        rootFocusRequester.requestFocus()
    }

    val enabledHabits = remember(config) {
        config.habits.filter { it.enabled }.ifEmpty { listOf(HabitConfig(HabitType.WATER)) }
    }
    val orderedHabits = remember(enabledHabits, refreshTick, config) {
        val now = System.currentTimeMillis()
        enabledHabits.sortedWith(
            compareBy<HabitConfig> { h ->
                val ms = prefs.getNextTriggerMs(h.type)
                if (ms > now) ms else Long.MAX_VALUE
            }.thenBy { it.type.priority }
        )
    }
    val safeIndex = selectedUpNextIndex % orderedHabits.size
    val focusedHabit = orderedHabits[safeIndex]
    val nextTriggerMs = remember(focusedHabit, refreshTick, config) {
        prefs.getNextTriggerMs(focusedHabit.type)
    }
    val lastLoggedHabit = remember(refreshTick) { prefs.getLastLoggedHabit() }
    val ambientAccent by animateColorAsState(
        targetValue = accentForHabit(lastLoggedHabit),
        animationSpec = tween(650),
        label = "wearAmbient"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050508))
            .focusRequester(rootFocusRequester)
            .focusable()
            .onRotaryScrollEvent { event ->
                val deltaPx = event.verticalScrollPixels * 1.35f
                when (pagerState.currentPage) {
                    0 -> {
                        rotaryAccumPx += deltaPx
                        if (kotlin.math.abs(rotaryAccumPx) >= 95f) {
                            val step = if (rotaryAccumPx > 0f) 1 else -1
                            selectedUpNextIndex = (selectedUpNextIndex + step + orderedHabits.size) % orderedHabits.size
                            WearHaptics.playTap(context, strong = false)
                            rotaryAccumPx = 0f
                        }
                    }
                    3 -> scope.launch { habitsListState.animateScrollBy(deltaPx) }
                    4 -> scope.launch { settingsListState.animateScrollBy(deltaPx) }
                    else -> {
                        rotaryAccumPx += deltaPx
                        if (kotlin.math.abs(rotaryAccumPx) >= 120f) {
                            val next = if (rotaryAccumPx > 0f) {
                                (pagerState.currentPage + 1).coerceAtMost(pageCount - 1)
                            } else {
                                (pagerState.currentPage - 1).coerceAtLeast(0)
                            }
                            if (next != pagerState.currentPage) {
                                scope.launch { pagerState.animateScrollToPage(next) }
                                WearHaptics.playTap(context, strong = false)
                            }
                            rotaryAccumPx = 0f
                        }
                    }
                }
                true
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ambientAccent.copy(alpha = 0.26f),
                        ambientAccent.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = center
            )
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.25f
            ),
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> UpNextWatchPage(
                    habit = focusedHabit,
                    sequenceLabel = if (safeIndex == 0) "UP NEXT" else "NEXT #${safeIndex + 1}",
                    nextTriggerMs = nextTriggerMs,
                    isPaused = config.enginePaused,
                    onLog = {
                        WearHaptics.playTap(context, strong = true)
                        scope.launch {
                            onQuickLog(focusedHabit.type, focusedHabit.incrementAmount)
                            selectedUpNextIndex = 0
                            refreshTick++
                        }
                    },
                    onCycle = {
                        WearHaptics.playTap(context, strong = false)
                        selectedUpNextIndex = (selectedUpNextIndex + 1) % orderedHabits.size
                    }
                )

                1 -> DailyRingsWatchPage(
                    prefs = prefs,
                    config = config,
                    refreshTick = refreshTick
                )

                2 -> NudgeEngineWatchPage(
                    config = config,
                    onToggle = {
                        WearHaptics.playTap(context, strong = true)
                        config = onToggleEngine(!config.enginePaused)
                    },
                    onQuickLog = { type ->
                        WearHaptics.playTap(context, strong = true)
                        val amt = config.configFor(type).incrementAmount
                        scope.launch {
                            onQuickLog(type, amt)
                            refreshTick++
                        }
                    }
                )

                3 -> AllHabitsWatchPage(
                    prefs = prefs,
                    config = config,
                    refreshTick = refreshTick,
                    listState = habitsListState,
                    onQuickLog = { type, amt ->
                        WearHaptics.playTap(context, strong = true)
                        scope.launch {
                            onQuickLog(type, amt)
                            refreshTick++
                        }
                    }
                )

                4 -> WatchSettingsAndTestsPage(
                    prefs = prefs,
                    listState = settingsListState,
                    onFlushSync = {
                        WearHaptics.playTap(context, strong = false)
                        scope.launch { onFlushSync() }
                    },
                    onTestNudge = { type ->
                        WearHaptics.playTap(context, strong = true)
                        onTestNudge(type)
                    }
                )
            }
        }

        if (pagerState.currentPage < 3) {
            WatchTopStatusClock(
                isPaused = config.enginePaused,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) { idx ->
                val active = pagerState.currentPage == idx
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(if (active) 12.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (active) TextInk else MatteTrack)
                )
            }
        }
    }
}

@Composable
private fun WatchTopStatusClock(
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var timeStr by remember {
        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                delay(15.seconds)
            }
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (isPaused) Color(0xFFFBBF24) else Color(0xFF34D399))
        )
        Text(
            text = timeStr,
            color = TextInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            style = TabularStyle
        )
        Text(
            text = if (isPaused) "Paused" else "Active",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun UpNextWatchPage(
    habit: HabitConfig,
    sequenceLabel: String,
    nextTriggerMs: Long,
    isPaused: Boolean,
    onLog: () -> Unit,
    onCycle: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(habit, isPaused, lifecycleOwner) {
        if (isPaused) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1.seconds)
            }
        }
    }

    val accent = accentForHabit(habit.type)
    val intervalSec = (habit.intervalMinutes * 60L).coerceAtLeast(60L)
    val remainingSec = if (isPaused || (nextTriggerMs <= 0L)) {
        intervalSec
    } else {
        ((nextTriggerMs - nowMs) / 1000L).coerceAtLeast(0L)
    }

    val isQuietDeferred = (!isPaused) && (remainingSec > intervalSec)
    val countdownText = if (isPaused) "PAUSED" else PulseFormat.countdown(remainingSec)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = iconForHabit(habit.type),
                contentDescription = habit.type.label,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = sequenceLabel,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = habit.type.shortPrompt,
            color = TextInk,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(4.dp))
        Text(
            text = countdownText,
            color = if (isPaused || isQuietDeferred) TextMuted else TextInk,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            style = TabularStyle
        )

        Text(
            text = if (isQuietDeferred) "Quiet hours" else "Next in ${habit.intervalMinutes}m",
            color = TextMuted,
            fontSize = 10.sp
        )

        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(accent)
                    .clickable(onClick = onLog)
                    .padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Log",
                    tint = Color.Black,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "+${habit.incrementAmount} ${habit.type.unitFor(habit.incrementAmount)}",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = TabularStyle
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MatteCardBg)
                    .clickable(onClick = onCycle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Next Habit",
                    tint = TextInk,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun DailyRingsWatchPage(
    prefs: WearPrefs,
    config: ScheduleConfig,
    refreshTick: Int
) {
    val waterCfg = config.configFor(HabitType.WATER)
    val stepsCfg = config.configFor(HabitType.STEPS)
    val standCfg = config.configFor(HabitType.STAND)

    val waterVal = remember(refreshTick) { prefs.getTodayTotal(HabitType.WATER) }
    val stepsVal = remember(refreshTick) { prefs.getTodayTotal(HabitType.STEPS) }
    val standVal = remember(refreshTick) { prefs.getTodayTotal(HabitType.STAND) }

    val waterPct = (waterVal.toFloat() / waterCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val stepsPct = (stepsVal.toFloat() / stepsCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val standPct = (standVal.toFloat() / standCfg.dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val overallPct = (((waterPct + stepsPct + standPct) / 3f) * 100f).toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 28.dp, bottom = 24.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "DAILY RINGS",
            color = TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier.size(114.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 7.5.dp.toPx()
                val gap = 3.5.dp.toPx()

                fun drawRing(inset: Float, progress: Float, color: Color) {
                    val topLeft = Offset(inset, inset)
                    val sz = Size(size.width - inset * 2f, size.height - inset * 2f)
                    drawArc(
                        color = MatteTrack,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = sz,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = color,
                            startAngle = -90f,
                            sweepAngle = (progress * 360f).coerceAtLeast(8f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = sz,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }

                drawRing(strokeW / 2f, waterPct, Color(0xFF38BDF8))
                drawRing(strokeW / 2f + strokeW + gap, stepsPct, Color(0xFF34D399))
                drawRing(strokeW / 2f + (strokeW + gap) * 2f, standPct, Color(0xFFFBBF24))
            }

            Text(
                text = "$overallPct%",
                color = TextInk,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                style = TabularStyle
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val waterL = String.format(Locale.US, "%.1fL", waterVal / 1000f)
            RingStatText(waterL, Color(0xFF38BDF8))
            RingStatText("$stepsVal stp", Color(0xFF34D399))
            RingStatText("$standVal/${standCfg.dailyGoal}m", Color(0xFFFBBF24))
        }
    }
}

@Composable
private fun RingStatText(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        style = TabularStyle
    )
}

@Composable
private fun NudgeEngineWatchPage(
    config: ScheduleConfig,
    onToggle: () -> Unit,
    onQuickLog: (HabitType) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "NUDGE ENGINE",
            color = TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RowShape)
                .background(MatteCardBg)
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (config.enginePaused) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = if (config.enginePaused) Color(0xFFFBBF24) else Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column {
                    Text(
                        text = if (config.enginePaused) "Paused" else "Active Mode",
                        color = TextInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${String.format(Locale.US, "%02d:00", config.quietEndHour)} \u2013 ${String.format(Locale.US, "%02d:00", config.quietStartHour)}",
                        color = TextMuted,
                        fontSize = 9.sp,
                        style = TabularStyle
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (config.enginePaused) Color(0xFFFBBF24) else Color(0xFF34D399))
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            QuickActionOrb(
                icon = Icons.Rounded.WaterDrop,
                label = "+${config.configFor(HabitType.WATER).incrementAmount}ml",
                accent = Color(0xFF38BDF8),
                onClick = { onQuickLog(HabitType.WATER) }
            )
            QuickActionOrb(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                label = "+${config.configFor(HabitType.STEPS).incrementAmount}",
                accent = Color(0xFF34D399),
                onClick = { onQuickLog(HabitType.STEPS) }
            )
            QuickActionOrb(
                icon = Icons.Rounded.AccessibilityNew,
                label = "Stand",
                accent = Color(0xFFFBBF24),
                onClick = { onQuickLog(HabitType.STAND) }
            )
        }
    }
}

@Composable
private fun QuickActionOrb(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .size(width = 52.dp, height = 54.dp)
            .clip(OrbShape)
            .background(MatteOrbBg)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = TextInk,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            style = TabularStyle
        )
    }
}

@OptIn(ExperimentalWearFoundationApi::class)
@Composable
private fun AllHabitsWatchPage(
    prefs: WearPrefs,
    config: ScheduleConfig,
    refreshTick: Int,
    listState: ScalingLazyListState,
    onQuickLog: (HabitType, Int) -> Unit
) {
    val enabled = remember(config) { config.habits.filter { it.enabled } }

    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = rememberActiveFocusRequester()
                ),
            state = listState,
            contentPadding = PaddingValues(top = 24.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item(key = "hdr") {
                Text(
                    text = "ALL HABITS",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp)
                )
            }
            items(enabled, key = { it.type.name }) { habitCfg ->
                val total = remember(refreshTick) { prefs.getTodayTotal(habitCfg.type) }
                val accent = accentForHabit(habitCfg.type)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RowShape)
                        .background(MatteCardBg)
                        .clickable { onQuickLog(habitCfg.type, habitCfg.incrementAmount) }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = iconForHabit(habitCfg.type),
                        contentDescription = habitCfg.type.label,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = habitCfg.type.label,
                            color = TextInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$total/${habitCfg.dailyGoal} ${habitCfg.type.unit} \u2022 ${habitCfg.intervalMinutes}m",
                            color = TextMuted,
                            fontSize = 9.sp,
                            style = TabularStyle
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Log",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        PositionIndicator(scalingLazyListState = listState)
    }
}

@OptIn(ExperimentalWearFoundationApi::class)
@Composable
private fun WatchSettingsAndTestsPage(
    prefs: WearPrefs,
    listState: ScalingLazyListState,
    onFlushSync: () -> Unit,
    onTestNudge: (HabitType) -> Unit
) {
    val context = LocalContext.current
    var hapticStyle by remember { mutableStateOf(prefs.getHapticStyle()) }
    var tapHaptics by remember { mutableStateOf(prefs.isTapHapticsEnabled()) }

    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = rememberActiveFocusRequester()
                ),
            state = listState,
            contentPadding = PaddingValues(top = 24.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item(key = "shdr") {
                Text(
                    text = "SETTINGS & TESTS",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp)
                )
            }

            item(key = "haptic_style") {
                WatchSettingRow(
                    icon = Icons.Rounded.Vibration,
                    accent = Color(0xFFA78BFA),
                    title = "Nudge Haptics",
                    subtitle = hapticStyle.label,
                    onClick = {
                        val entries = HapticStyle.entries
                        val next = entries[(hapticStyle.ordinal + 1) % entries.size]
                        hapticStyle = next
                        prefs.setHapticStyle(next)
                        WearHaptics.playNudge(context, styleOverride = next)
                    }
                )
            }

            item(key = "tap_haptic") {
                WatchSettingRow(
                    icon = Icons.Rounded.TouchApp,
                    accent = Color(0xFF34D399),
                    title = "Touch Feedback",
                    subtitle = if (tapHaptics) "Enabled" else "Off",
                    onClick = {
                        tapHaptics = !tapHaptics
                        prefs.setTapHapticsEnabled(tapHaptics)
                        if (tapHaptics) WearHaptics.playTap(context, strong = true)
                    }
                )
            }

            item(key = "test_steps") {
                WatchSettingRow(
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    accent = Color(0xFF34D399),
                    title = "Test Step Verify",
                    subtitle = "Hardware step counter",
                    onClick = { onTestNudge(HabitType.STEPS) }
                )
            }

            item(key = "test_water") {
                WatchSettingRow(
                    icon = Icons.Rounded.NotificationsActive,
                    accent = Color(0xFF38BDF8),
                    title = "Test Water Nudge",
                    subtitle = "Preview haptic alert",
                    onClick = { onTestNudge(HabitType.WATER) }
                )
            }

            item(key = "test_stand") {
                WatchSettingRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    accent = Color(0xFFFBBF24),
                    title = "Test Stand Nudge",
                    subtitle = "Accelerometer detect",
                    onClick = { onTestNudge(HabitType.STAND) }
                )
            }

            item(key = "sync_now") {
                WatchSettingRow(
                    icon = Icons.Rounded.Sync,
                    accent = Color(0xFFFBBF24),
                    title = "Sync to Phone",
                    subtitle = "Flush offline logs",
                    onClick = onFlushSync
                )
            }
        }
        PositionIndicator(scalingLazyListState = listState)
    }
}

@Composable
private fun WatchSettingRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RowShape)
            .background(MatteCardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextMuted, fontSize = 9.sp)
        }
    }
}

private fun iconForHabit(type: HabitType): ImageVector = when (type) {
    HabitType.WATER -> Icons.Rounded.WaterDrop
    HabitType.STAND -> Icons.Rounded.AccessibilityNew
    HabitType.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    HabitType.EYE_REST -> Icons.Rounded.Visibility
    HabitType.POSTURE -> Icons.Rounded.SelfImprovement
    HabitType.STRETCH -> Icons.Rounded.SelfImprovement
}

private fun accentForHabit(type: HabitType): Color = when (type) {
    HabitType.WATER -> Color(0xFF38BDF8)
    HabitType.STAND -> Color(0xFFFBBF24)
    HabitType.STEPS -> Color(0xFF34D399)
    HabitType.EYE_REST -> Color(0xFFA78BFA)
    HabitType.POSTURE -> Color(0xFFFB7185)
    HabitType.STRETCH -> Color(0xFF2DD4BF)
}
