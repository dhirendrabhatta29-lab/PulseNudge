package com.pulsenudge.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsenudge.common.HabitType

@Composable
fun ExpressiveBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgDeep)
    )
}

private val DefaultCardBorder = BorderStroke(0.75.dp, BorderGlass)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    containerColor: Color = SurfaceGlass,
    border: BorderStroke? = DefaultCardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactiveMod = if (onClick != null || onLongClick != null) {
        modifier
            .clip(shape)
            .combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = { onLongClick?.invoke() }
            )
    } else {
        modifier
    }

    Surface(
        modifier = interactiveMod,
        shape = shape,
        color = containerColor,
        border = border
    ) {
        Column(content = content)
    }
}

fun habitIcon(type: HabitType): ImageVector = when (type) {
    HabitType.WATER -> Icons.Rounded.WaterDrop
    HabitType.STAND -> Icons.Rounded.AccessibilityNew
    HabitType.STEPS -> Icons.Rounded.DirectionsWalk
    HabitType.EYE_REST -> Icons.Rounded.Visibility
    HabitType.POSTURE -> Icons.Rounded.SelfImprovement
    HabitType.STRETCH -> Icons.Rounded.SelfImprovement
}