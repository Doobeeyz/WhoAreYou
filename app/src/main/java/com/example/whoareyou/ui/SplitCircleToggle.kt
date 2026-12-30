package com.example.whoareyou.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val Gap = 6.dp
private const val GLOW_ALPHA = 0.4f
private const val GLOW_FADE_MS = 600

@Composable
fun SplitCircleToggle(
    diameter: Dp,
    left: HalfToggle,
    right: HalfToggle,
    modifier: Modifier = Modifier
) {
    val leftGlow by animateFloatAsState(
        if (left.checked) 1f else 0f, tween(GLOW_FADE_MS), label = "leftGlow"
    )
    val rightGlow by animateFloatAsState(
        if (right.checked) 1f else 0f, tween(GLOW_FADE_MS), label = "rightGlow"
    )
    Row(
        modifier = modifier
            .size(diameter)
            .drawBehind {
                drawGlow(left.glowColor, leftGlow, centerX = size.width * 0.2f)
                drawGlow(right.glowColor, rightGlow, centerX = size.width * 0.8f)
            },
        horizontalArrangement = Arrangement.Absolute.spacedBy(Gap)
    ) {
        val halfWidth = (diameter - Gap) / 2
        HalfCircleButton(left, isLeft = true, Modifier.width(halfWidth))
        HalfCircleButton(right, isLeft = false, Modifier.width(halfWidth))
    }
}

private fun DrawScope.drawGlow(color: Color?, strength: Float, centerX: Float) {
    if (color == null || strength == 0f) return
    val center = Offset(centerX, size.height / 2)
    val radius = size.height
    val alpha = GLOW_ALPHA * strength
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.45f to color.copy(alpha = alpha * 0.6f),
            0.75f to color.copy(alpha = alpha * 0.17f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

class HalfToggle(
    val label: String,
    @param:DrawableRes val icon: Int,
    val checked: Boolean,
    val activeColor: Color,
    val onActiveColor: Color,
    val onCheckedChange: (Boolean) -> Unit,
    val glowColor: Color? = null
)

@Composable
private fun HalfCircleButton(toggle: HalfToggle, isLeft: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        if (toggle.checked) toggle.activeColor else colors.surfaceContainerHighest,
        label = "background"
    )
    val foreground by animateColorAsState(
        if (toggle.checked) toggle.onActiveColor else colors.onSurfaceVariant,
        label = "foreground"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "scale")

    Column(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (isLeft) 1f else 0f, 0.5f)
            }
            .clip(if (isLeft) LeftHalf else RightHalf)
            .background(background)
            .toggleable(
                value = toggle.checked,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Switch,
                onValueChange = toggle.onCheckedChange
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(toggle.icon),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(40.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = toggle.label,
            color = foreground,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = if (toggle.checked) "Включено" else "Выключено",
            color = foreground,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1
        )
    }
}

private val LeftHalf = HalfCircleShape(isLeft = true)
private val RightHalf = HalfCircleShape(isLeft = false)

private class HalfCircleShape(private val isLeft: Boolean) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val circleLeft = if (isLeft) 0f else size.width - size.height
        val circle = Path().apply {
            addOval(Rect(circleLeft, 0f, circleLeft + size.height, size.height))
        }
        val bounds = Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
        return Outline.Generic(Path.combine(PathOperation.Intersect, circle, bounds))
    }
}
