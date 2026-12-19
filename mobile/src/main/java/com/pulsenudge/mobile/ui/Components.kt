package com.pulsenudge.mobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsenudge.common.HabitType

val ShapeCardLarge = RoundedCornerShape(24.dp)
val ShapeCardMedium = RoundedCornerShape(20.dp)
val ShapePill = RoundedCornerShape(50)
private val CardHairlineBorder = BorderStroke(0.5.dp, Color(0x16FFFFFF))

@Composable
fun AmbientGradientBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(650),
        label = "ambientAccent"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(BgCanvas)
    ) {
        val topCenter = Offset(size.width * 0.18f, size.height * 0.08f)
        val topRadius = size.maxDimension * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedAccent.copy(alpha = 0.24f),
                    animatedAccent.copy(alpha = 0.09f),
                    Color.Transparent
                ),
                center = topCenter,
                radius = topRadius
            ),
            radius = topRadius,
            center = topCenter
        )

        val bottomCenter = Offset(size.width * 0.85f, size.height * 0.82f)
        val bottomRadius = size.maxDimension * 0.62f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedAccent.copy(alpha = 0.14f),
                    animatedAccent.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = bottomCenter,
                radius = bottomRadius
            ),
            radius = bottomRadius,
            center = bottomCenter
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PulseCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    shape: Shape = when (cornerRadius) {
        24.dp -> ShapeCardLarge
        20.dp -> ShapeCardMedium
        else -> RoundedCornerShape(cornerRadius)
    },
    containerColor: Color = SurfaceCard,
    border: BorderStroke? = CardHairlineBorder,
    content: @Composable ColumnScope.() -> Unit
) {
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
    HabitType.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    HabitType.EYE_REST -> Icons.Rounded.Visibility
    HabitType.POSTURE -> Icons.Rounded.SelfImprovement
    HabitType.STRETCH -> Icons.Rounded.SelfImprovement
}

fun habitAccent(type: HabitType): Color = when (type) {
    HabitType.WATER -> AccentSky
    HabitType.STAND -> AccentAmber
    HabitType.STEPS -> AccentMint
    HabitType.EYE_REST -> AccentViolet
    HabitType.POSTURE -> AccentRose
    HabitType.STRETCH -> AccentTeal
}
