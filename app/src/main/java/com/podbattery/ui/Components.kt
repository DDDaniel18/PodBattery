package com.podbattery.ui

import com.podbattery.ui.i18n.LocalStrings
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.podbattery.model.LidState
import com.podbattery.ui.theme.Cyber
import com.podbattery.ui.theme.LocalSkin
import com.podbattery.ui.theme.Skin
import kotlin.math.roundToInt

// Every component draws itself in the active look (LocalSkin): Cyber = neon, mono, cut corners;
// Apple = system font, rounded cards, iOS colors.

/** Screen background: neon grid for Cyber, plain system background for Apple. */
fun Modifier.skinBackground(skin: Skin): Modifier = drawBehind {
    drawRect(skin.background)
    if (!skin.isCyber) return@drawBehind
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

private val CutPanelShape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
private val RoundPanelShape = RoundedCornerShape(22.dp)

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val skin = LocalSkin.current
    val base = if (skin.isCyber) {
        val line = (accent ?: skin.accent).copy(alpha = 0.55f)
        modifier.clip(CutPanelShape).background(skin.panel.copy(alpha = 0.88f)).border(1.dp, line, CutPanelShape)
    } else {
        modifier.clip(RoundPanelShape).background(skin.panel)
    }
    Column(base.padding(16.dp), content = content)
}

/** Small heading: "// HEADING" in Cyber, plain gray text in Apple. */
@Composable
fun SectionLabel(text: String, color: Color? = null) {
    val skin = LocalSkin.current
    if (skin.isCyber) {
        Text("// ${text.uppercase()}", color = color ?: skin.dim, fontFamily = skin.font, fontSize = 11.sp, letterSpacing = 2.sp)
    } else {
        Text(text, color = color ?: skin.dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun BodyText(text: String, color: Color? = null, size: Int = 13) {
    val skin = LocalSkin.current
    val actualSize = if (skin.isCyber) size else size + 2
    Text(text, color = color ?: skin.text, fontFamily = skin.font, fontSize = actualSize.sp, lineHeight = (actualSize + 5).sp)
}

@Composable
fun ActionButton(text: String, onClick: () -> Unit, accent: Color? = null) {
    val skin = LocalSkin.current
    val color = accent ?: skin.accent
    if (skin.isCyber) {
        val shape = CutCornerShape(8.dp)
        Box(
            Modifier
                .clip(shape)
                .border(1.dp, color, shape)
                .background(color.copy(alpha = 0.10f))
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text("> ${text.uppercase()}", color = color, fontFamily = skin.font, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.5.sp)
        }
    } else {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(color)
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Dot + label, e.g. "Connected". Pulses in Cyber. */
@Composable
fun StatusDot(label: String, color: Color, pulsing: Boolean) {
    val skin = LocalSkin.current
    val alpha = if (pulsing && skin.isCyber) {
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
        if (skin.isCyber) {
            Text(label.uppercase(), color = color, fontFamily = skin.font, fontSize = 11.sp, letterSpacing = 2.sp)
        } else {
            Text(label, color = skin.dim, fontSize = 13.sp)
        }
    }
}

private fun glow(color: Color) = TextStyle(shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = 24f))

/** Battery ring for one earbud (or the case): segmented neon (Cyber) or smooth iOS ring (Apple). */
@Composable
fun BudRing(
    label: String,
    percent: Int?,
    charging: Boolean,
    inEar: Boolean,
    modifier: Modifier = Modifier,
    ringSize: Dp = 148.dp,
) {
    val skin = LocalSkin.current
    val color = skin.levelColor(percent)
    val fill by animateFloatAsState((percent ?: 0) / 100f, tween(900), label = "fill")
    val pulse = if (charging && skin.isCyber) {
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
                if (skin.isCyber) {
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
                            drawArc(skin.dim.copy(alpha = 0.22f), angle, seg - gap, false, topLeft, arcSize, style = Stroke(stroke))
                        }
                    }
                    drawCircle(color.copy(alpha = 0.25f), radius = arcSize.minDimension / 2 - stroke * 1.4f, style = Stroke(1.dp.toPx()))
                } else {
                    // iOS battery widget: full circle, gray track, colored progress from the top.
                    val stroke = (ringSize.value * 0.07f).dp.toPx()
                    val inset = stroke / 2 + 2.dp.toPx()
                    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                    val topLeft = Offset(inset, inset)
                    drawArc(skin.dim.copy(alpha = 0.25f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    drawArc(color, -90f, 360f * fill, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    percent?.toString() ?: "--",
                    color = if (skin.isCyber) color else skin.text,
                    fontFamily = skin.font,
                    fontWeight = if (skin.isCyber) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = (ringSize.value * if (skin.isCyber) 0.23f else 0.2f).sp,
                    style = if (skin.isCyber) glow(color) else TextStyle.Default,
                )
                Text(
                    "%",
                    color = (if (skin.isCyber) color else skin.text).copy(alpha = 0.7f),
                    fontFamily = skin.font,
                    fontSize = (ringSize.value * 0.095f).sp,
                    modifier = Modifier.padding(bottom = (ringSize.value * 0.04f).dp),
                )
            }
        }
        if (skin.isCyber) {
            Text(label.uppercase(), color = skin.text, fontFamily = skin.font, fontSize = 14.sp, letterSpacing = 4.sp)
        } else {
            Text(label, color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        val t = LocalStrings.current
        when {
            charging -> Tag("⚡ ${t.charging}", skin.charging)
            inEar -> Tag("◉ ${t.inEar}", skin.inEar)
            percent == null -> Tag(t.noSignal, skin.dim)
            skin.isCyber -> Tag(t.standby, skin.dim)
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    val skin = LocalSkin.current
    if (skin.isCyber) {
        val shape = CutCornerShape(4.dp)
        Text(
            text.uppercase(),
            color = color,
            fontFamily = skin.font,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            modifier = Modifier
                .border(1.dp, color.copy(alpha = 0.6f), shape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    } else {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Case battery: segmented power bar (Cyber) or rounded iOS bar (Apple). */
@Composable
fun CaseBar(percent: Int?, charging: Boolean, lid: LidState, modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    val color = skin.levelColor(percent)
    val fill by animateFloatAsState((percent ?: 0) / 100f, tween(900), label = "caseFill")
    val t = LocalStrings.current

    Panel(modifier.fillMaxWidth(), accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (skin.isCyber) {
                Text(t.case.uppercase(), color = skin.text, fontFamily = skin.font, fontSize = 14.sp, letterSpacing = 4.sp)
            } else {
                Text(t.case, color = skin.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            when (lid) {
                LidState.OPEN -> Tag(t.lidOpen, skin.accent)
                LidState.CLOSED -> Tag(t.lidClosed, skin.dim)
                LidState.UNKNOWN -> {}
            }
            if (charging) {
                Spacer(Modifier.width(6.dp))
                Tag("⚡ ${t.charging}", skin.charging)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (skin.isCyber) {
                val segments = 20
                val lit = (fill * segments).roundToInt()
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(segments) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(16.dp)
                                .background(if (i < lit) color else skin.dim.copy(alpha = 0.22f))
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(skin.dim.copy(alpha = 0.25f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill.coerceIn(0f, 1f))
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(color)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                percent?.let { "$it%" } ?: "--",
                color = if (skin.isCyber) color else skin.text,
                fontFamily = skin.font,
                fontWeight = if (skin.isCyber) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = if (skin.isCyber) 22.sp else 17.sp,
                style = if (skin.isCyber) glow(color) else TextStyle.Default,
            )
        }
    }
}

/** "Searching" animation: radar sweep (Cyber) or system spinner (Apple). */
@Composable
fun Searching(modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    if (!skin.isCyber) {
        CircularProgressIndicator(modifier.padding(vertical = 24.dp).size(40.dp), color = skin.dim, strokeWidth = 3.dp)
        return
    }
    val angle by rememberInfiniteTransition(label = "radar").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "radarAngle",
    )
    Canvas(modifier.padding(vertical = 12.dp).size(200.dp)) {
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

/** Headline while searching: blinking terminal cursor in Cyber. */
@Composable
fun SearchingText(text: String) {
    val skin = LocalSkin.current
    if (!skin.isCyber) {
        Text(text, color = skin.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        return
    }
    val phase by rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "cursorPhase",
    )
    BodyText(text.uppercase() + if (phase < 0.5f) "_" else " ", color = skin.accent)
}

/** Option picker (segmented control). When not [enabled] it is dimmed and ignores taps. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, enabled: Boolean = true) {
    val skin = LocalSkin.current
    val outer = if (skin.isCyber) CutCornerShape(8.dp) else RoundedCornerShape(10.dp)
    val inner = if (skin.isCyber) CutCornerShape(6.dp) else RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(outer)
            .background(if (skin.isCyber) skin.background else skin.dim.copy(alpha = 0.15f))
            .then(if (skin.isCyber) Modifier.border(1.dp, skin.accent.copy(alpha = 0.5f), outer) else Modifier)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(inner)
                    .background(
                        when {
                            !isSelected -> Color.Transparent
                            skin.isCyber -> skin.accent.copy(alpha = 0.2f)
                            else -> skin.panel
                        }
                    )
                    .clickable(enabled = enabled) { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (skin.isCyber) label.uppercase() else label,
                    color = if (isSelected) (if (skin.isCyber) skin.accent else skin.text) else skin.dim,
                    fontFamily = skin.font,
                    fontSize = if (skin.isCyber) 12.sp else 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = if (skin.isCyber) 2.sp else 0.sp,
                )
            }
        }
    }
}

/**
 * One row of a settings-style list: name on the left, value or action on the right. Rows share the
 * same height; [onClick] makes the whole row tappable. [divider] draws a thin line above it.
 * [checked] shows a switch on the right instead of [value].
 */
@Composable
fun SettingsRow(
    label: String,
    value: String? = null,
    valueColor: Color? = null,
    labelColor: Color? = null,
    divider: Boolean = true,
    checked: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    if (divider) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (skin.isCyber) skin.accent2.copy(alpha = 0.25f) else skin.dim.copy(alpha = 0.25f))
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = if (checked != null) 4.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (skin.isCyber) label.uppercase() else label,
            color = labelColor ?: skin.text,
            fontFamily = skin.font,
            fontSize = if (skin.isCyber) 13.sp else 16.sp,
            letterSpacing = if (skin.isCyber) 1.5.sp else 0.sp,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                value,
                color = valueColor ?: skin.dim,
                fontFamily = skin.font,
                fontSize = if (skin.isCyber) 12.sp else 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp).weight(1f, fill = false),
            )
        }
        if (checked != null) {
            Switch(
                checked = checked,
                onCheckedChange = onClick?.let { { _: Boolean -> it() } },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = if (skin.isCyber) skin.background else Color.White,
                    checkedTrackColor = if (skin.isCyber) skin.accent else skin.good,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = if (skin.isCyber) skin.dim else Color.White,
                    uncheckedTrackColor = skin.dim.copy(alpha = 0.3f),
                    uncheckedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
