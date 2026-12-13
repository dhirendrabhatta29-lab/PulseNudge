package com.pulsenudge.wear.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import com.pulsenudge.wear.scheduler.NudgeScheduler
import com.pulsenudge.wear.tile.PulseNudgeTileService
import kotlinx.coroutines.launch

class NudgeActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var stepSensor: Sensor? = null
    private var baselineSteps: Float? = null
    private var targetSteps: Int = 250
    private var walkedSteps by mutableIntStateOf(0)
    private var sensorActive by mutableStateOf(false)
    private var completedOnce = false

    private lateinit var habitType: HabitType
    private var triggeredAt: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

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
        }

        setContent {
            MaterialTheme {
                NudgeOverlayScreen(
                    habitType = habitType,
                    incrementLabel = if (habitType == HabitType.STEPS && sensorActive) {
                        "$walkedSteps / $targetSteps steps"
                    } else {
                        "+${habitCfg.incrementAmount} ${habitType.unitFor(habitCfg.incrementAmount)}"
                    },
                    stepProgress = if (habitType == HabitType.STEPS && sensorActive) {
                        (walkedSteps.toFloat() / targetSteps.toFloat()).coerceIn(0f, 1f)
                    } else null,
                    onDone = {
                        val loggedAmount = if (habitType == HabitType.STEPS && walkedSteps > 0) {
                            walkedSteps
                        } else {
                            habitCfg.incrementAmount
                        }
                        completeAndFinish(loggedAmount)
                    },
                    onSnooze = {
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

    override fun onResume() {
        super.onResume()
        stepSensor?.let { sensor ->
            sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
        val totalSinceBoot = event.values.firstOrNull() ?: return
        if (baselineSteps == null) {
            baselineSteps = totalSinceBoot
        }
        val delta = (totalSinceBoot - (baselineSteps ?: totalSinceBoot)).toInt().coerceAtLeast(0)
        walkedSteps = delta
        if (delta >= targetSteps && !completedOnce) {
            triggerHapticPulse(celebration = true)
            completeAndFinish(delta)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun completeAndFinish(amount: Int) {
        if (completedOnce) return
        completedOnce = true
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
