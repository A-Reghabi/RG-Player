package com.rgplayer.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rgplayer.shared.ui.theme.RgPlayerColors

private val PlayerSliderTrackBackground = Color(0xFF4D4D4D)
private val PlayerSliderTrackHeight = 4.dp
private val PlayerSliderThumbRadius = 6.dp // 12.dp diameter crisp white circle

/**
 * Authentic modern slim 4dp pill slider for playback progress and volume controls.
 *
 * - Inactive track: `#4D4D4D`, 4dp pill with rounded caps.
 * - Active fill: pure white normally, transitioning smoothly to [RgPlayerColors.BrightAccent]
 *   while hovered, focused, or actively dragged.
 * - Thumb: crisp 12dp white circle shown on hover, focus, drag, or when [alwaysShowThumb] is true.
 * - Accessible: exposes `progressBarRangeInfo` & `setProgress` semantics for TalkBack/screen readers,
 *   keyboard focus + Left/Right/Home/End stepping, and configurable touch hitbox height.
 */
@Composable
fun PlayerSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    alwaysShowThumb: Boolean = false,
    touchHeight: Dp = 24.dp,
    stepFraction: Float = 0.05f,
    contentDescription: String = "Slider",
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    var isDragging by remember { mutableStateOf(false) }

    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)

    val rangeStart = valueRange.start
    val rangeSpan = (valueRange.endInclusive - rangeStart).takeIf { it > 0f } ?: 1f
    val fraction = ((value - rangeStart) / rangeSpan).coerceIn(0f, 1f)

    val isActive = enabled && (isHovered || isDragging || isFocused)
    val shouldShowThumb = enabled && (isActive || alwaysShowThumb)

    val accentColor = RgPlayerColors.BrightAccent
    val activeTrackColor by animateColorAsState(
        targetValue = when {
            !enabled -> RgPlayerColors.EssentialBase.copy(alpha = 0.4f)
            isActive -> accentColor
            else -> RgPlayerColors.EssentialBase
        },
        animationSpec = tween(durationMillis = 120),
        label = "playerSliderActiveTrack",
    )
    val inactiveTrackColor = if (enabled) {
        PlayerSliderTrackBackground
    } else {
        PlayerSliderTrackBackground.copy(alpha = 0.45f)
    }
    val thumbScale by animateFloatAsState(
        targetValue = if (shouldShowThumb) 1f else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "playerSliderThumbScale",
    )

    Canvas(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp)
            .height(touchHeight)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                    range = valueRange,
                )
                if (enabled) {
                    setProgress { target ->
                        val clamped = target.coerceIn(currentRange.start, currentRange.endInclusive)
                        currentOnValueChange(clamped)
                        currentOnValueChangeFinished?.invoke()
                        true
                    }
                }
            }
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .onPreviewKeyEvent { keyEvent ->
                if (!enabled || keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val span = (currentRange.endInclusive - currentRange.start).coerceAtLeast(0f)
                val step = span * stepFraction.coerceIn(0.01f, 0.25f)
                val next = when (keyEvent.key) {
                    Key.DirectionLeft, Key.DirectionDown -> (currentValue - step).coerceIn(currentRange.start, currentRange.endInclusive)
                    Key.DirectionRight, Key.DirectionUp -> (currentValue + step).coerceIn(currentRange.start, currentRange.endInclusive)
                    Key.MoveHome -> currentRange.start
                    Key.MoveEnd -> currentRange.endInclusive
                    else -> return@onPreviewKeyEvent false
                }
                currentOnValueChange(next)
                currentOnValueChangeFinished?.invoke()
                true
            }
            .hoverable(interactionSource = interactionSource, enabled = enabled)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val updated = sliderPositionToValue(
                            x = offset.x,
                            widthPx = size.width.toFloat(),
                            thumbRadiusPx = PlayerSliderThumbRadius.toPx(),
                            range = currentRange,
                        )
                        currentOnValueChange(updated)
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnValueChangeFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val updated = sliderPositionToValue(
                            x = change.position.x,
                            widthPx = size.width.toFloat(),
                            thumbRadiusPx = PlayerSliderThumbRadius.toPx(),
                            range = currentRange,
                        )
                        currentOnValueChange(updated)
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        val updated = sliderPositionToValue(
                            x = offset.x,
                            widthPx = size.width.toFloat(),
                            thumbRadiusPx = PlayerSliderThumbRadius.toPx(),
                            range = currentRange,
                        )
                        currentOnValueChange(updated)
                        currentOnValueChangeFinished?.invoke()
                    },
                )
            },
    ) {
        val trackHeightPx = PlayerSliderTrackHeight.toPx()
        val thumbRadiusPx = PlayerSliderThumbRadius.toPx()
        val centerY = size.height / 2f

        val trackStart = thumbRadiusPx
        val trackEnd = (size.width - thumbRadiusPx).coerceAtLeast(trackStart)
        val trackWidth = (trackEnd - trackStart).coerceAtLeast(0f)
        val activeEnd = trackStart + trackWidth * fraction

        // Full background track
        drawLine(
            color = inactiveTrackColor,
            start = Offset(trackStart, centerY),
            end = Offset(trackEnd, centerY),
            strokeWidth = trackHeightPx,
            cap = StrokeCap.Round,
        )

        // Active filled track
        if (fraction > 0f) {
            drawLine(
                color = activeTrackColor,
                start = Offset(trackStart, centerY),
                end = Offset(activeEnd, centerY),
                strokeWidth = trackHeightPx,
                cap = StrokeCap.Round,
            )
        }

        // Crisp 12dp white circular thumb (with keyboard focus halo when focused)
        if (thumbScale > 0.01f) {
            val scaledRadius = thumbRadiusPx * thumbScale
            if (isFocused) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.45f),
                    radius = scaledRadius + 4.dp.toPx(),
                    center = Offset(activeEnd, centerY),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.32f * thumbScale),
                radius = scaledRadius + 1.dp.toPx(),
                center = Offset(activeEnd, centerY + 0.5.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = scaledRadius,
                center = Offset(activeEnd, centerY),
            )
        }
    }
}

private fun sliderPositionToValue(
    x: Float,
    widthPx: Float,
    thumbRadiusPx: Float,
    range: ClosedFloatingPointRange<Float>,
): Float {
    val usableWidth = (widthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)
    val normalized = ((x - thumbRadiusPx) / usableWidth).coerceIn(0f, 1f)
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 0f
    return (range.start + normalized * span).coerceIn(range.start, range.endInclusive)
}
