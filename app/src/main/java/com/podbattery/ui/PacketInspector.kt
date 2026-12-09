package com.podbattery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.podbattery.ble.CapturedPacket
import com.podbattery.ble.Dissector
import com.podbattery.ble.Field
import com.podbattery.ui.theme.Cyber
import com.podbattery.ui.theme.LocalSkin

private val MonoFont = Cyber.Mono
private const val FONT = 10.5f

/**
 * Wireshark-style capture view: packet list (No./Time/Source/Protocol/Length/Info),
 * packet details tree and hex dump. Tapping a detail field highlights its bytes.
 */
@Composable
fun PacketInspector(capture: List<CapturedPacket>, captureStart: Long, onClear: () -> Unit) {
    val skin = LocalSkin.current
    var paused by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<List<CapturedPacket>>(emptyList()) }
    var selected by remember { mutableStateOf<CapturedPacket?>(null) }
    var selectedField by remember { mutableStateOf<Field?>(null) }
    val shown = if (paused) frozen else capture
    val listState = rememberLazyListState()

    // Follow new packets like Wireshark's auto-scroll, unless paused.
    LaunchedEffect(shown.lastOrNull()?.no) {
        if (!paused && shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex)
    }

    val line = skin.dim.copy(alpha = 0.35f)
    val rowTint = skin.accent.copy(alpha = 0.10f)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Toolbar
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(if (paused) "▶ Resume" else "■ Stop", {
                if (!paused) frozen = capture
                paused = !paused
            }, if (paused) skin.good else skin.low)
            ActionButton("Clear", {
                onClear(); frozen = emptyList(); selected = null; selectedField = null
            }, skin.dim)
        }
        MonoLine("Displayed: ${shown.size}${if (paused) " (stopped)" else ""}", skin.dim)

        // Packet list
        Column(Modifier.fillMaxWidth().border(1.dp, line)) {
            Row(Modifier.fillMaxWidth().background(skin.dim.copy(alpha = 0.18f)).padding(vertical = 3.dp)) {
                Cells("No.", "Time", "Source", "Protocol", "Len", "Info", skin.text, bold = true)
            }
            LazyColumn(Modifier.fillMaxWidth().height(200.dp), state = listState) {
                items(shown, key = { it.no }) { c ->
                    val isSel = selected?.no == c.no
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (isSel) skin.accent else rowTint)
                            .clickable { selected = c; selectedField = null }
                            .padding(vertical = 2.dp)
                    ) {
                        Cells(
                            c.no.toString(),
                            "%.3f".format((c.packet.timestamp - captureStart) / 1000.0),
                            c.packet.address.takeLast(8),
                            "BLE",
                            c.packet.bytes.size.toString(),
                            Dissector.info(c.packet.bytes),
                            if (isSel) skin.background else skin.text,
                        )
                    }
                }
            }
        }

        val sel = selected
        if (sel == null) {
            MonoLine("Tap a packet to dissect it.", skin.dim)
        } else {
            // Packet details
            Column(Modifier.fillMaxWidth().border(1.dp, line).padding(6.dp)) {
                val expanded = remember(sel.no) { mutableStateMapOf<String, Boolean>() }
                Dissector.dissect(sel, captureStart).forEachIndexed { i, f ->
                    FieldTree(f, "$i", 0, expanded, selectedField) { selectedField = it }
                }
            }
            // Hex dump
            HexDump(sel.packet.bytes, selectedField, Modifier.fillMaxWidth().border(1.dp, line).padding(6.dp))
        }
    }
}

@Composable
private fun Cells(no: String, time: String, src: String, proto: String, len: String, info: String, color: Color, bold: Boolean = false) {
    @Composable
    fun cell(text: String, w: Int) = Text(
        text, color = color, fontFamily = MonoFont, fontSize = FONT.sp, lineHeight = 14.sp, maxLines = 1,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        overflow = TextOverflow.Clip, modifier = Modifier.width(w.dp).padding(horizontal = 3.dp),
    )
    cell(no, 34); cell(time, 52); cell(src, 60); cell(proto, 34); cell(len, 26)
    Text(
        info, color = color, fontFamily = MonoFont, fontSize = FONT.sp, lineHeight = 14.sp, maxLines = 1,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp),
    )
}

@Composable
private fun FieldTree(
    f: Field,
    path: String,
    depth: Int,
    expanded: MutableMap<String, Boolean>,
    selected: Field?,
    onSelect: (Field) -> Unit,
) {
    val skin = LocalSkin.current
    val hasKids = f.children.isNotEmpty()
    val open = expanded[path] ?: (depth > 0 || path == "2") // Apple section open by default
    val isSel = selected === f
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isSel) skin.accent else Color.Transparent)
            .clickable {
                if (hasKids) expanded[path] = !open
                onSelect(f)
            }
            .padding(start = (depth * 14).dp, top = 1.dp, bottom = 1.dp)
    ) {
        Text(
            (if (hasKids) (if (open) "▾ " else "▸ ") else "  ") + f.label,
            color = if (isSel) skin.background else skin.text,
            fontFamily = MonoFont, fontSize = FONT.sp, lineHeight = 14.sp,
        )
    }
    if (hasKids && open) {
        f.children.forEachIndexed { i, c -> FieldTree(c, "$path.$i", depth + 1, expanded, selected, onSelect) }
    }
}

@Composable
private fun HexDump(bytes: ByteArray, field: Field?, modifier: Modifier) {
    val skin = LocalSkin.current
    val range = field?.takeIf { it.start >= 0 }?.let { it.start until it.start + it.length }
    val hi = SpanStyle(background = skin.accent, color = skin.background)
    val text = buildAnnotatedString {
        for (row in bytes.indices step 16) {
            withStyle(SpanStyle(color = skin.dim)) { append("%04x  ".format(row)) }
            for (i in row until row + 16) {
                if (i == row + 8) append(" ")
                if (i < bytes.size) {
                    val s = "%02x".format(bytes[i])
                    if (range != null && i in range) withStyle(hi) { append(s) } else append(s)
                    append(" ")
                } else append("   ")
            }
            append(" ")
            for (i in row until minOf(row + 16, bytes.size)) {
                val c = (bytes[i].toInt() and 0xFF).let { if (it in 0x20..0x7E) it.toChar() else '.' }
                if (range != null && i in range) withStyle(hi) { append(c) } else append(c)
            }
            if (row + 16 < bytes.size) append("\n")
        }
    }
    Column(modifier.horizontalScroll(rememberScrollState())) {
        Text(text, color = skin.text, fontFamily = MonoFont, fontSize = FONT.sp, lineHeight = 14.sp, softWrap = false)
    }
}

@Composable
private fun MonoLine(text: String, color: Color) {
    Text(text, color = color, fontFamily = MonoFont, fontSize = 11.sp)
}

