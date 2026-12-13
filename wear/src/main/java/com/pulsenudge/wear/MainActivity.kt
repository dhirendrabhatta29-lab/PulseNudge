package com.pulsenudge.wear

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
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
            initialConfig.habits.any { (it.enabled) && (prefs.getNextTriggerMs(it.type) == 0L) }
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
    var currentPage by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val rootFocusRequester = remember { FocusRequester() }

    val habitsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    var config by remember { mutableStateOf(prefs.getConfig()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var selectedUpNextIndex by remember { mutableIntStateOf(0) }
    var rotaryAccumPx by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        rootFocusRequester.requestFocus()
    }

    val enabledHabits = remember(config) {
        config.habits.filter { it.enabled }.ifEmpty { listOf(HabitConfig(HabitType.WATER)) }
    }
    val focusedHabit = enabledHabits[selectedUpNextIndex % enabledHabits.size]
    val nextTriggerMs = remember(focusedHabit, refreshTick, config) {
        prefs.getNextTriggerMs(focusedHabit.type)
    }

    val glowColor = when (currentPage) {
        0 -> Color(focusedHabit.type.accentHex)
        1 -> Color(0xFF60B8FF)
        2 -> if (config.enginePaused) Color(0xFFF7C664) else Color(0xFF5CE1A6)
        else -> Color(0xFF60B8FF)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onRotaryScrollEvent { event ->
                val deltaPx = event.verticalScrollPixels * 1.35f
                when (currentPage) {
                    0 -> {
                        // Rotating bezel on Up Next cycles habits smoothly
                        rotaryAccumPx += deltaPx
                        if (kotlin.math.abs(rotaryAccumPx) >= 95f) {
                            val step = if (rotaryAccumPx > 0f) 1 else -1
                            selectedUpNextIndex = (selectedUpNextIndex + step + enabledHabits.size) % enabledHabits.size
                            WearHaptics.playTap(context, strong = false)
                            rotaryAccumPx = 0f
                        }
                    }
                    3 -> {
                        scope.launch { habitsListState.animateScrollBy(deltaPx) }
                    }
                    4 -> {
                        scope.launch { settingsListState.animateScrollBy(deltaPx) }
                    }
                    else -> {
                        // Gentle bezel step between pages on Hero/Rings/Engine
                        rotaryAccumPx += deltaPx
                        if (kotlin.math.abs(rotaryAccumPx) >= 120f) {
                            val next = if (rotaryAccumPx > 0f) (currentPage + 1) % pageCount
                            else (currentPage - 1 + pageCount) % pageCount
                            currentPage = next
                            WearHaptics.playTap(context, strong = false)
                            rotaryAccumPx = 0f
                        }
                    }
                }
                true
            }
    ) {
        if (currentPage < 3) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.50f
                    ),
                    radius = size.minDimension * 0.50f,
                    center = center
                )
            }
        }

        // Smooth crossfade page switcher without heavy pager drag lag
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                fadeIn(tween(150)) togetherWith fadeOut(tween(110))
            },
            label = "wearPageSwitch",
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> UpNextWatchPage(
                    habit = focusedHabit,
                    nextTriggerMs = nextTriggerMs,
                    isPaused = config.enginePaused,
                    onLog = {
                        WearHaptics.playTap(context, strong = true)
                        scope.launch {
                            onQuickLog(focusedHabit.type, focusedHabit.incrementAmount)
                            refreshTick++
                        }
                    },
                    onCycle = {
                        WearHaptics.playTap(context, strong = false)
                        selectedUpNextIndex = (selectedUpNextIndex + 1) % enabledHabits.size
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

        if (currentPage < 3) {
            WatchTopStatusClock(
                isPaused = config.enginePaused,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            )
        }

        // Bottom Navigation Bar with Prev / 5 Dots / Next so swiping or tapping is effortless
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        WearHaptics.playTap(context, strong = false)
                        currentPage = (currentPage - 1 + pageCount) % pageCount
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev", tint = Color(0xFF8E8E98), modifier = Modifier.size(15.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pageCount) { idx ->
                    val active = currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (active) 13.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (active) Color(0xFF60B8FF) else Color(0xFF2B2D38))
                            .clickable {
                                WearHaptics.playTap(context, strong = false)
                                currentPage = idx
                            }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        WearHaptics.playTap(context, strong = false)
                        currentPage = (currentPage + 1) % pageCount
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = Color(0xFF8E8E98), modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun WatchTopStatusClock(
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    var timeStr by remember {
        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    LaunchedEffect(Unit) {
        while (true) {
            timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            delay(15.seconds)
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isPaused) Color(0xFFF7C664) else Color(0xFF5CE1A6))
        )
        Text(
            text = timeStr,
            color = Color(0xFFE2E8F0),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = if (isPaused) "Paused" else "Active",
            color = if (isPaused) Color(0xFFF7C664) else Color(0xFF60B8FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun UpNextWatchPage(
    habit: HabitConfig,
    nextTriggerMs: Long,
    isPaused: Boolean,
    onLog: () -> Unit,
    onCycle: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(habit, isPaused) {
        while (!isPaused) {
            nowMs = System.currentTimeMillis()
            delay(1.seconds)
        }
    }

    val accent = Color(habit.type.accentHex)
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
        Icon(
            imageVector = iconForHabit(habit.type),
            contentDescription = habit.type.label,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )

        Spacer(Modifier.height(4.dp))
        Text(
            text = habit.type.shortPrompt,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(4.dp))
        Text(
            text = countdownText,
            color = if (isPaused || isQuietDeferred) Color(0xFF8E8E98) else Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        Text(
            text = if (isQuietDeferred) "Quiet hours" else "Next in ${habit.intervalMinutes}m",
            color = Color(0xFF8E8E98),
            fontSize = 10.sp
        )

        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent)
                    .clickable(onClick = onLog)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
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
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1C1C23))
                    .clickable(onClick = onCycle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Next Habit",
                    tint = Color(0xFFE2E8F0),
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
            .padding(top = 28.dp, bottom = 28.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "DAILY RINGS",
            color = Color(0xFF8E8E98),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier.size(108.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 7.5.dp.toPx()
                val gap = 3.5.dp.toPx()

                fun drawRing(inset: Float, progress: Float, color: Color) {
                    val topLeft = Offset(inset, inset)
                    val sz = Size((size.width) - (inset * 2f), (size.height) - (inset * 2f))
                    drawArc(
                        color = color.copy(alpha = 0.16f),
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

                drawRing(strokeW / 2f, waterPct, Color(0xFF60B8FF))
                drawRing(strokeW / 2f + strokeW + gap, stepsPct, Color(0xFF5CE1A6))
                drawRing(strokeW / 2f + (strokeW + gap) * 2f, standPct, Color(0xFFF7C664))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$overallPct%",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Daily Goal",
                    color = Color(0xFF8E8E98),
                    fontSize = 8.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val waterL = String.format(Locale.US, "%.1fL", waterVal / 1000f)
            RingStatChip(waterL, Color(0xFF60B8FF))
            RingStatChip("$stepsVal stp", Color(0xFF5CE1A6))
            RingStatChip("$standVal/${standCfg.dailyGoal}m", Color(0xFFF7C664))
        }
    }
}

@Composable
private fun RingStatChip(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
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
            color = Color(0xFF8E8E98),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF141419))
                .border(
                    0.75.dp,
                    if (config.enginePaused) Color(0x44F7C664) else Color(0x445CE1A6),
                    RoundedCornerShape(20.dp)
                )
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (config.enginePaused) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = if (config.enginePaused) Color(0xFFF7C664) else Color(0xFF5CE1A6),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (config.enginePaused) "Paused" else "Active Mode",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${String.format(Locale.US, "%02d:00", config.quietEndHour)} \u2013 ${String.format(Locale.US, "%02d:00", config.quietStartHour)}",
                        color = Color(0xFF8E8E98),
                        fontSize = 9.sp
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (config.enginePaused) Color(0xFFF7C664) else Color(0xFF5CE1A6))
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
                accent = Color(0xFF60B8FF),
                onClick = { onQuickLog(HabitType.WATER) }
            )
            QuickActionOrb(
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                label = "+${config.configFor(HabitType.STEPS).incrementAmount}",
                accent = Color(0xFF5CE1A6),
                onClick = { onQuickLog(HabitType.STEPS) }
            )
            QuickActionOrb(
                icon = Icons.Rounded.AccessibilityNew,
                label = "Stand",
                accent = Color(0xFFF7C664),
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
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(androidx.wear.compose.foundation.ExperimentalWearFoundationApi::class)
@Composable
private fun AllHabitsWatchPage(
    prefs: WearPrefs,
    config: ScheduleConfig,
    refreshTick: Int,
    listState: LazyListState,
    onQuickLog: (HabitType, Int) -> Unit
) {
    val enabled = remember(config) { config.habits.filter { it.enabled } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .rotaryScrollable(
                behavior = androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults.behavior(scrollableState = listState),
                focusRequester = androidx.wear.compose.foundation.rememberActiveFocusRequester()
            ),
        state = listState,
        contentPadding = PaddingValues(top = 24.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item(key = "hdr") {
            Text(
                text = "ALL HABITS",
                color = Color(0xFF8E8E98),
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
            val accent = Color(habitCfg.type.accentHex)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF141419))
                    .border(0.75.dp, Color(0x14FFFFFF), RoundedCornerShape(22.dp))
                    .clickable { onQuickLog(habitCfg.type, habitCfg.incrementAmount) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForHabit(habitCfg.type),
                        contentDescription = habitCfg.type.label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habitCfg.type.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$total/${habitCfg.dailyGoal} ${habitCfg.type.unit} \u2022 ${habitCfg.intervalMinutes}m",
                        color = Color(0xFF8E8E98),
                        fontSize = 9.sp
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Log",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(androidx.wear.compose.foundation.ExperimentalWearFoundationApi::class)
@Composable
private fun WatchSettingsAndTestsPage(
    prefs: WearPrefs,
    listState: LazyListState,
    onFlushSync: () -> Unit,
    onTestNudge: (HabitType) -> Unit
) {
    val context = LocalContext.current
    var hapticStyle by remember { mutableStateOf(prefs.getHapticStyle()) }
    var tapHaptics by remember { mutableStateOf(prefs.isTapHapticsEnabled()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .rotaryScrollable(
                behavior = androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults.behavior(scrollableState = listState),
                focusRequester = androidx.wear.compose.foundation.rememberActiveFocusRequester()
            ),
        state = listState,
        contentPadding = PaddingValues(top = 24.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item(key = "shdr") {
            Text(
                text = "SETTINGS & TESTS",
                color = Color(0xFF8E8E98),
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
                accent = Color(0xFFB89CFF),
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
                accent = Color(0xFF5CE1A6),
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
                accent = Color(0xFF5CE1A6),
                title = "Test Step Verify",
                subtitle = "Hardware step counter",
                onClick = { onTestNudge(HabitType.STEPS) }
            )
        }

        item(key = "test_water") {
            WatchSettingRow(
                icon = Icons.Rounded.NotificationsActive,
                accent = Color(0xFF60B8FF),
                title = "Test Water Nudge",
                subtitle = "Preview haptic alert",
                onClick = { onTestNudge(HabitType.WATER) }
            )
        }

        item(key = "sync_now") {
            WatchSettingRow(
                icon = Icons.Rounded.Sync,
                accent = Color(0xFFF7C664),
                title = "Sync to Phone",
                subtitle = "Flush offline logs",
                onClick = onFlushSync
            )
        }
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
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF141419))
            .border(0.75.dp, Color(0x14FFFFFF), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF8E8E98), fontSize = 9.sp)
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