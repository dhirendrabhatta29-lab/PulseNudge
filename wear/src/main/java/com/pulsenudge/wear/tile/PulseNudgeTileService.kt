package com.pulsenudge.wear.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.pulsenudge.common.DeviceSource
import com.pulsenudge.common.HabitLogEntry
import com.pulsenudge.common.HabitType
import com.pulsenudge.common.LogStatus
import com.pulsenudge.wear.data.WearPrefs
import com.pulsenudge.wear.data.WearSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PulseNudgeTileService : TileService() {
    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val prefs = WearPrefs(this)
        val config = prefs.getConfig()

        val clickedType = when (requestParams.currentState.lastClickableId) {
            ID_LOG_WATER -> HabitType.WATER
            ID_LOG_STAND -> HabitType.STAND
            ID_LOG_STEPS -> HabitType.STEPS
            else -> null
        }

        if (clickedType != null) {
            val amount = config.configFor(clickedType).incrementAmount
            prefs.addTodayTotal(clickedType, amount)
            val now = System.currentTimeMillis()
            val entry = HabitLogEntry(
                type = clickedType,
                amount = amount,
                status = LogStatus.COMPLETED,
                source = DeviceSource.WATCH,
                triggeredAtEpochMs = now,
                respondedAtEpochMs = now
            )
            tileScope.launch {
                WearSyncManager(applicationContext).pushLog(entry)
            }
        }

        val waterTotal = prefs.getTodayTotal(HabitType.WATER)
        val waterGoal = config.configFor(HabitType.WATER).dailyGoal
        val standTotal = prefs.getTodayTotal(HabitType.STAND)
        val standGoal = config.configFor(HabitType.STAND).dailyGoal
        val stepsTotal = prefs.getTodayTotal(HabitType.STEPS)
        val stepsGoal = config.configFor(HabitType.STEPS).dailyGoal

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF06090F.toInt()))
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setAll(dp(12f))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(styledText("PULSENUDGE", 11f, 0xFF38BDF8.toInt(), bold = true))
                    .addContent(vSpace(6f))
                    .addContent(habitTileRow(ID_LOG_WATER, "Water", "$waterTotal/$waterGoal ml", 0xFF38BDF8.toInt()))
                    .addContent(vSpace(5f))
                    .addContent(habitTileRow(ID_LOG_STAND, "Stand", "$standTotal/$standGoal min", 0xFF34D399.toInt()))
                    .addContent(vSpace(5f))
                    .addContent(habitTileRow(ID_LOG_STEPS, "Steps", "$stepsTotal/$stepsGoal", 0xFFA78BFA.toInt()))
                    .addContent(vSpace(7f))
                    .addContent(openAppPill())
                    .build()
            )
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(30 * 60 * 1000L)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()

        com.pulsenudge.wear.scheduler.NudgeScheduler.ensureAllScheduled(applicationContext, config)

        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
    }

    private fun habitTileRow(
        id: String,
        label: String,
        progress: String,
        accentColor: Int
    ): LayoutElementBuilders.LayoutElement {
        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId(id)
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()

        return LayoutElementBuilders.Row.Builder()
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(clickable)
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF111827.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(16f)).build())
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(10f)).setEnd(dp(10f)).setTop(dp(5f)).setBottom(dp(5f))
                            .build()
                    )
                    .build()
            )
            .addContent(styledText("+ $label  ", 12f, accentColor, bold = true))
            .addContent(styledText(progress, 11f, 0xFFE2E8F0.toInt(), bold = false))
            .build()
    }

    private fun openAppPill(): LayoutElementBuilders.LayoutElement {
        val launch = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName("com.pulsenudge.wear.MainActivity")
                    .build()
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId(ID_OPEN_APP)
                            .setOnClick(launch)
                            .build()
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF1E293B.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(14f)).build())
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(12f)).setEnd(dp(12f)).setTop(dp(4f)).setBottom(dp(4f))
                            .build()
                    )
                    .build()
            )
            .addContent(styledText("Open App", 10f, 0xFF94A3B8.toInt(), bold = true))
            .build()
    }

    private fun styledText(text: String, sizeSp: Float, colorInt: Int, bold: Boolean) =
        LayoutElementBuilders.Text.Builder()
            .setText(text)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(sizeSp))
                    .setColor(argb(colorInt))
                    .setWeight(
                        if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD
                        else LayoutElementBuilders.FONT_WEIGHT_NORMAL
                    )
                    .build()
            )
            .build()

    private fun vSpace(heightDp: Float) =
        LayoutElementBuilders.Spacer.Builder().setHeight(dp(heightDp)).build()

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
        private const val ID_LOG_WATER = "LOG_WATER"
        private const val ID_LOG_STAND = "LOG_STAND"
        private const val ID_LOG_STEPS = "LOG_STEPS"
        private const val ID_OPEN_APP = "OPEN_APP"
    }
}