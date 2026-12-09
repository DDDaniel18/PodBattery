package com.podbattery.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.podbattery.model.LidState
import com.podbattery.ui.theme.Cyber
import kotlin.math.roundToInt

/** Black background with a faint neon grid and a glow from the top. */
fun Modifier.cyberGrid(): Modifier = drawBehind {
    drawRect(Cyber.Background)
    val step = 28.dp.toPx()
    var x = 0f
    while (x < size.width) {
        drawLine(Cyber.GridLine, Offset(x, 0f), Offset(x, size.height), 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(Cyber.GridLine, Offset(0f, y), Offset(size.width, y), 1f)
        y += step
    }
    drawRect(
        Brush.verticalGradient(
            listOf(Cyber.Cyan.copy(alpha = 0.10f), Color.Transparent),
            endY = size.height * 0.45f,
        )
    )
}

private val PanelShape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)

@Composable
fun CyberPanel(
    modifier: Modifier = Modifier,
    accent: Color = Cyber.Cyan,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(PanelShape)
            .background(Cyber.Panel.copy(alpha = 0.88f))
            .border(1.dp, accent.copy(alpha = 0.55f), PanelShape)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, color: Color = Cyber.Dim) {
    Text(
        "// ${text.uppercase()}",
        color = color,
        fontFamily = Cyber.Mono,
        fontSize = 11.sp,
        letterSpacing = 2.sp,
    )
}

@Composable
fun MonoText(text: String, color: Color = Cyber.Text, size: Int = 13) {
    Text(text, color = color, fontFamily = Cyber.Mono, fontSize = size.sp, lineHeight = (size + 5).sp)
}

@Composable
fun CyberButton(text: String, onClick: () -> Unit, accent: Color = Cyber.Cyan) {
    val shape = CutCornerShape(8.dp)
    Box(
        Modifier
            .clip(shape)
            .border(1.dp, accent, shape)
            .background(accent.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(
            "> ${text.uppercase()}",
            color = accent,
            fontFamily = Cyber.Mono,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 1.5.sp,
        )
    }
}

/** Pulsing dot + label, e.g. "SCANNING". */
@Composable
fun StatusDot(label: String, color: Color, pulsing: Boolean) {
    val alpha = if (pulsing) {
        rememberInfiniteTransition(label = "dot").animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "dotAlpha",
        ).value
    } else 1f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = alpha))
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, fontFamily = Cyber.Mono, fontSize = 11.sp, letterSpacing = 2.sp)
    }
}

private fun glow(color: Color) = TextStyle(shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = 24f))

/** Segmented neon ring for one earbud. */
@Composable
fun BudRing(
    label: String,
    percent: Int?,
    charging: Boolean,
    inEar: Boolean,
    modifier: Modifier = Modifier,
    ringSize: Dp = 148.dp,
) {
    val color = Cyber.levelColor(percent)
    val fill by animateFloatAsState((percent ?: 0) / 100f, tween(900), label = "fill")
    val pulse = if (charging) {
        rememberInfiniteTransition(label = "charge").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "chargeAlpha",
        ).value
    } else 1f

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val segments = 24
                val totalSweep = 270f
                val startAngle = 135f
                val seg = totalSweep / segments
                val gap = 3f
                val stroke = 9.dp.toPx()
                val inset = stroke * 1.4f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                val lit = (fill * segments).roundToInt()
                for (i in 0 until segments) {
                    val angle = startAngle + i * seg
                    if (i < lit) {
                        drawArc(color.copy(alpha = 0.18f * pulse), angle, seg - gap, false, topLeft, arcSize, style = Stroke(stroke * 2.2f))
                        drawArc(color.copy(alpha = pulse), angle, seg - gap, false, topLeft, arcSize, style = Stroke(stroke))
                    } else {
                        drawArc(Cyber.Dim.copy(alpha = 0.22f), angle, seg - gap, false, topLeft, arcSize, style = Stroke(stroke))
                    }
                }
                drawCircle(
                    color.copy(alpha = 0.25f),
                    radius = arcSize.minDimension / 2 - stroke * 1.4f,
                    style = Stroke(1.dp.toPx()),
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    percent?.toString() ?: "--",
                    color = color,
                    fontFamily = Cyber.Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = (ringSize.value * 0.23f).sp,
                    style = glow(color),
                )
                Text(
                    "%",
                    color = color.copy(alpha = 0.7f),
                    fontFamily = Cyber.Mono,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        Text(label.uppercase(), color = Cyber.Text, fontFamily = Cyber.Mono, fontSize = 14.sp, letterSpacing = 4.sp)
        Spacer(Modifier.height(4.dp))
        when {
            charging -> Tag("⚡ CHARGING", Cyber.Yellow)
            inEar -> Tag("◉ IN EAR", Cyber.Magenta)
            percent == null -> Tag("NO SIGNAL", Cyber.Dim)
            else -> Tag("STANDBY", Cyber.Dim)
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    val shape = CutCornerShape(4.dp)
    Text(
        text,
        color = color,
        fontFamily = Cyber.Mono,
        fontSize = 10.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Segmented power bar for the case. */
@Composable
fun CaseBar(percent: Int?, charging: Boolean, lid: LidState, modifier: Modifier = Modifier) {
    val color = Cyber.levelColor(percent)
    val fill by animateFloatAsState((percent ?: 0) / 100f, tween(900), label = "caseFill")
    val segments = 20
    val lit = (fill * segments).roundToInt()

    CyberPanel(modifier.fillMaxWidth(), accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("CASE", color = Cyber.Text, fontFamily = Cyber.Mono, fontSize = 14.sp, letterSpacing = 4.sp)
            Spacer(Modifier.weight(1f))
            when (lid) {
                LidState.OPEN -> Tag("LID OPEN", Cyber.Cyan)
                LidState.CLOSED -> Tag("LID CLOSED", Cyber.Dim)
                LidState.UNKNOWN -> {}
            }
            if (charging) {
                Spacer(Modifier.width(6.dp))
                Tag("⚡ CHARGING", Cyber.Yellow)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(segments) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(16.dp)
                            .background(if (i < lit) color else Cyber.Dim.copy(alpha = 0.22f))
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                percent?.let { "$it%" } ?: "--",
                color = color,
                fontFamily = Cyber.Mono,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                style = glow(color),
            )
        }
    }
}

/** Rotating radar sweep for the "searching" state. */
@Composable
fun Radar(modifier: Modifier = Modifier) {
    val angle by rememberInfiniteTransition(label = "radar").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "radarAngle",
    )
    Canvas(modifier.size(200.dp)) {
        val r = size.minDimension / 2
        for (k in 1..3) {
            drawCircle(Cyber.Cyan.copy(alpha = 0.25f), r * k / 3, style = Stroke(1.dp.toPx()))
        }
        drawLine(Cyber.Cyan.copy(alpha = 0.15f), Offset(center.x, 0f), Offset(center.x, size.height), 1f)
        drawLine(Cyber.Cyan.copy(alpha = 0.15f), Offset(0f, center.y), Offset(size.width, center.y), 1f)
        rotate(angle) {
            drawArc(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.15f to Cyber.Cyan.copy(alpha = 0.45f),
                    0.151f to Color.Transparent,
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
            )
        }
        drawCircle(Cyber.Cyan, 4.dp.toPx())
    }
}

/** Text with a blinking terminal cursor. */
@Composable
fun BlinkingText(text: String, color: Color = Cyber.Cyan) {
    val on by rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "cursorPhase",
    )
    MonoText(text + if (on < 0.5f) "_" else " ", color = color)
}
