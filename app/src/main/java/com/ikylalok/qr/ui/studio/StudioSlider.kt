package com.ikylalok.qr.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StudioSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float,
    defaultValue: Float,
    formatValue: (Float) -> String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pct = ((value - min) / (max - min)).coerceIn(0f, 1f)
    val isChanged = abs(value - defaultValue) > 0.0001f
    val latestOnChange by rememberUpdatedState(onChange)

    fun snapAndEmit(fraction: Float) {
        val raw = min + fraction.coerceIn(0f, 1f) * (max - min)
        val snapped = (raw / step).roundToInt() * step
        val clamped = snapped.coerceIn(min, max)
        latestOnChange(clamped)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(QrColors.ControlSurface)
                .semantics { contentDescription = "$label ${formatValue(value)}" },
        ) {
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(min, max, step, widthPx) {
                        detectTapGestures(
                            onDoubleTap = { latestOnChange(defaultValue) },
                            onTap = { offset -> snapAndEmit(offset.x / widthPx) },
                        )
                    }
                    .pointerInput(min, max, step, widthPx) {
                        detectDragGestures(
                            onDragStart = { offset -> snapAndEmit(offset.x / widthPx) },
                            onDrag = { change, _ ->
                                change.consume()
                                snapAndEmit(change.position.x / widthPx)
                            },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(pct)
                        .background(QrColors.SliderFill),
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        fontFamily = GeneralSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = QrColors.Ink,
                    )
                    Text(
                        text = formatValue(value),
                        fontFamily = GeneralSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = QrColors.Ink,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        if (isChanged) {
            Box(
                modifier = Modifier
                    .width(32.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(QrColors.ControlSurface)
                    .clickable { onChange(defaultValue) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RotateLeft,
                    contentDescription = "Reset $label",
                    tint = QrColors.Muted,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
