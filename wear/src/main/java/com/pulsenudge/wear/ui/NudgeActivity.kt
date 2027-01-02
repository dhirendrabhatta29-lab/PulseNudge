package com.pulsenudge.wear.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.tiles.TileService
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.wear.data.WearHaptics
import com.pulsenudge.wear.data.WearPrefs
import com.pulsenudge.wear.data.WearSyncManager
import com.pulsenudge.wear.scheduler.NudgeAlarmReceiver
import com.pulsenudge.wear.scheduler.NudgeScheduler
import com.pulsenudge.wear.tile.PulseNudgeTileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NudgeActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var stepSensor: Sensor? = null
    private var accelSensor: Sensor? = null
    private var baselineSteps: Float? = null
    private var targetSteps: Int = 250
    private var walkedSteps by mutableIntStateOf(0)
    private var activeMotionSec by mutableIntStateOf(0)
    private val targetMotionSec = 10
    private var lastMotionTickMs = 0L
    private var sensorActive by mutableStateOf(false)
    private var completedOnce = false
    private var screenTimeoutJob: Job? = null
    private var autoFinishJob: Job? = null
    private var repeatRingJob: Job? = null
    private var screenKeepExtendedUntilMs = 0L

    private lateinit var habitType: HabitType
    private var triggeredAt: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep nudge on screen until Done, Snooze, or Dismiss is tapped
            }
        })
        startTimeoutGuards()

        val typeName = intent.getStringExtra(NudgeScheduler.EXTRA_HABIT_TYPE) ?: HabitType.WATER.name
        habitType = runCatching { HabitType.valueOf(typeName) }.getOrDefault(HabitType.WATER)
        triggeredAt = intent.getLongExtra(NudgeScheduler.EXTRA_TRIGGERED_AT, System.currentTimeMillis())

        triggerHapticPulse(celebration = false)

        val prefs = WearPrefs(this)
        val config = prefs.getConfig()
        val habitCfg = config.configFor(habitType)
        targetSteps = habitCfg.incrementAmount.coerceAtLeast(10)

        if (habitType == HabitType.STEPS && hasActivityPermission()) {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            sensorActive = stepSensor != null
        } else if (habitType == HabitType.STAND || habitType == HabitType.STRETCH) {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensorActive = accelSensor != null
        }

        setContent {
            MaterialTheme {
                NudgeOverlayScreen(
                    habitType = habitType,
                    incrementLabel = when {
                        habitType == HabitType.STEPS && sensorActive -> "$walkedSteps / $targetSteps steps"
                        (habitType == HabitType.STAND || habitType == HabitType.STRETCH) && sensorActive ->
                            "Stand & move ($activeMotionSec/${targetMotionSec}s)"
                        else -> "+${habitCfg.incrementAmount} ${habitType.unitFor(habitCfg.incrementAmount)}"
                    },
                    stepProgress = when {
                        habitType == HabitType.STEPS && sensorActive ->
                            (walkedSteps.toFloat() / targetSteps.toFloat()).coerceIn(0f, 1f)
                        (habitType == HabitType.STAND || habitType == HabitType.STRETCH) && sensorActive ->
                            (activeMotionSec.toFloat() / targetMotionSec.toFloat()).coerceIn(0f, 1f)
                        else -> null
                    },
                    onDone = {
                        val loggedAmount = if (habitType == HabitType.STEPS && walkedSteps > 0) {
                            walkedSteps
                        } else {
                            habitCfg.incrementAmount
                        }
                        completeAndFinish(loggedAmount)
                    },
                    onSnooze = {
                        repeatRingJob?.cancel()
                        cancelOngoingNotification()
                        NudgeScheduler.scheduleNext(this, habitCfg, config, overrideDelayMinutes = 10)
                        lifecycleScope.launch {
                            WearSyncManager(this@NudgeActivity).pushLog(
                                HabitLogEntry(
                                    type = habitType,
                                    amount = 0,
                                    status = LogStatus.SNOOZED,
                                    source = DeviceSource.WATCH,
                                    triggeredAtEpochMs = triggeredAt
                                )
                            )
                            finish()
                        }
                    },
                    onDismiss = {
                        repeatRingJob?.cancel()
                        cancelOngoingNotification()
                        lifecycleScope.launch {
                            WearSyncManager(this@NudgeActivity).pushLog(
                                HabitLogEntry(
                                    type = habitType,
                                    amount = 0,
                                    status = LogStatus.DISMISSED,
                                    source = DeviceSource.WATCH,
                                    triggeredAtEpochMs = triggeredAt
                                )
                            )
                            finish()
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        stepSensor?.let { sensor ->
            sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        accelSensor?.let { sensor ->
            sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onDestroy() {
        screenTimeoutJob?.cancel()
        autoFinishJob?.cancel()
        repeatRingJob?.cancel()
        super.onDestroy()
    }

    private fun startTimeoutGuards() {
        val now = System.currentTimeMillis()
        screenKeepExtendedUntilMs = now + 60_000L
        screenTimeoutJob?.cancel()
        screenTimeoutJob = lifecycleScope.launch {
            while (true) {
                val remaining = (screenKeepExtendedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (remaining == 0L) break
                delay(remaining)
            }
            // Dim gently for 30s before releasing screen-on lock to save battery
            runCatching {
                val lp = window.attributes
                lp.screenBrightness = 0.05f
                window.attributes = lp
            }
            delay(30_000L)
            if (System.currentTimeMillis() >= screenKeepExtendedUntilMs) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                runCatching {
                    val lp = window.attributes
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    window.attributes = lp
                }
                sensorManager?.unregisterListener(this@NudgeActivity)
            }
        }
        resetAutoFinishTimer()

        repeatRingJob?.cancel()
        if (habitType == HabitType.WATER || habitType == HabitType.STEPS) {
            repeatRingJob = lifecycleScope.launch {
                val delays = longArrayOf(20_000L, 25_000L)
                for (waitMs in delays) {
                    delay(waitMs)
                    if (completedOnce || isFinishing || (habitType == HabitType.STEPS && walkedSteps > 0)) {
                        return@launch
                    }
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    runCatching {
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                    screenKeepExtendedUntilMs = maxOf(
                        screenKeepExtendedUntilMs,
                        System.currentTimeMillis() + 30_000L
                    )
                    WearHaptics.playNudge(this@NudgeActivity)
                    NudgeAlarmReceiver.playShortAlarmTone(this@NudgeActivity)
                }
            }
        }
    }

    private fun resetAutoFinishTimer() {
        autoFinishJob?.cancel()
        autoFinishJob = lifecycleScope.launch {
            delay(300_000L)
            if (!isFinishing && !completedOnce) {
                finish()
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSinceBoot = event.values.firstOrNull() ?: return
                if (baselineSteps == null) {
                    baselineSteps = totalSinceBoot
                }
                val delta = (totalSinceBoot - (baselineSteps ?: totalSinceBoot)).toInt().coerceAtLeast(0)
                if (delta > walkedSteps) {
                    repeatRingJob?.cancel()
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    runCatching {
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                    screenKeepExtendedUntilMs = System.currentTimeMillis() + 45_000L
                    resetAutoFinishTimer()
                }
                walkedSteps = delta
                if (delta >= targetSteps && !completedOnce) {
                    triggerHapticPulse(celebration = true)
                    completeAndFinish(delta)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (completedOnce || event.values.size < 3) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val mag = kotlin.math.sqrt(x * x + y * y + z * z)
                val linearDelta = kotlin.math.abs(mag - SensorManager.GRAVITY_EARTH)
                val now = System.currentTimeMillis()
                if (linearDelta > 1.35f && now - lastMotionTickMs >= 1_000L) {
                    lastMotionTickMs = now
                    activeMotionSec++
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    runCatching {
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                    val cap = now + 45_000L
                    val maxCap = now + 90_000L
                    screenKeepExtendedUntilMs = maxOf(screenKeepExtendedUntilMs, cap).coerceAtMost(maxCap)
                    resetAutoFinishTimer()
                    if (activeMotionSec >= targetMotionSec) {
                        triggerHapticPulse(celebration = true)
                        val amt = WearPrefs(this).getConfig().configFor(habitType).incrementAmount
                        completeAndFinish(amt)
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun completeAndFinish(amount: Int) {
        if (completedOnce) return
        completedOnce = true
        repeatRingJob?.cancel()
        cancelOngoingNotification()
        val prefs = WearPrefs(this)
        prefs.addTodayTotal(habitType, amount)
        TileService.getUpdater(this).requestUpdate(PulseNudgeTileService::class.java)
        lifecycleScope.launch {
            WearSyncManager(this@NudgeActivity).pushLog(
                HabitLogEntry(
                    type = habitType,
                    amount = amount,
                    status = LogStatus.COMPLETED,
                    source = DeviceSource.WATCH,
                    triggeredAtEpochMs = triggeredAt
                )
            )
            finish()
        }
    }

    private fun cancelOngoingNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(habitType.ordinal + 10)
    }

    private fun hasActivityPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED

    private fun triggerHapticPulse(celebration: Boolean) {
        WearHaptics.playNudge(this, celebration = celebration)
    }
}

@Composable
private fun NudgeOverlayScreen(
    habitType: HabitType,
    incrementLabel: String,
    stepProgress: Float?,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = when (habitType) {
        HabitType.WATER -> Color(0xFF38BDF8)
        HabitType.STAND -> Color(0xFFFBBF24)
        HabitType.STEPS -> Color(0xFF34D399)
        HabitType.EYE_REST -> Color(0xFFA78BFA)
        HabitType.POSTURE -> Color(0xFFFB7185)
        HabitType.STRETCH -> Color(0xFF2DD4BF)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (stepProgress != null) {
            CircularProgressIndicator(
                progress = stepProgress,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                indicatorColor = accent,
                trackColor = Color(0xFF222228),
                strokeWidth = 4.dp
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                drawCircle(
                    color = accent.copy(alpha = 0.25f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = habitType.label.uppercase(),
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = habitType.shortPrompt,
                color = Color(0xFFF5F5F7),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = incrementLabel,
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp),
                    colors = ButtonDefaults.secondaryButtonColors(
                        backgroundColor = Color(0xFF1C1C21),
                        contentColor = Color(0xFFF5F5F7)
                    )
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = onDone,
                    modifier = Modifier.size(54.dp),
                    colors = ButtonDefaults.primaryButtonColors(
                        backgroundColor = accent,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Done", modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = onSnooze,
                    modifier = Modifier.size(40.dp),
                    colors = ButtonDefaults.secondaryButtonColors(
                        backgroundColor = Color(0xFF1C1C21),
                        contentColor = Color(0xFFF5F5F7)
                    )
                ) {
                    Icon(Icons.Rounded.Snooze, contentDescription = "Snooze 10m", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
