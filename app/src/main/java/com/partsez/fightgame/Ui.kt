package com.partsez.fightgame

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min

@Composable
fun App(g: Game) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { g.setSize(it.width, it.height) }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            g.tick
            g.render(this)
        }
        if (g.screen == 0) Menu(g) else Controls(g)
    }
}

@Composable
fun Menu(g: Game) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("BATYRLAR SOWESI", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7FE3FF))
            Text("Kompyuter bilen sowes", fontSize = 14.sp, color = Color.White)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ANSAT", "ORTA", "KYN").forEachIndexed { i, t ->
                    FilterChip(selected = g.diff == i, onClick = { g.diff = i }, label = { Text(t) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { g.startMatch() }) {
                Text("OYUNA BASLA", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Controls(g: Game) {
    val c = g.ctl
    Box(Modifier.fillMaxSize()) {
        // chepde: joystik
        Joystick(c, Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 18.dp).size(150.dp))
        // joystigin sagynda: gorag we calt
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 190.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            PadButton("GORAG", 62.dp, Color(0xFF2E7DD7), onDown = { c.block = true }, onUp = { c.block = false })
            PadButton("CALT", 54.dp, Color(0xFF8E44AD), onDown = { c.hit(B.DASH) })
        }
        // sagda: hereket dugmeleri
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadButton("AYLAN", 50.dp, Color(0xFF16A085), onDown = { c.hit(B.SPIN) })
                PadButton("YOKARY", 50.dp, Color(0xFF16A085), onDown = { c.hit(B.RISE) })
                PadButton("DEPME", 50.dp, Color(0xFFD35400), onDown = { c.hit(B.KICK) })
                PadButton("SUYS", 50.dp, Color(0xFFD35400), onDown = { c.hit(B.SLIDE) })
                PadButton("OK", 50.dp, Color(0xFF2980B9), onDown = { c.hit(B.BEAM) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                PadButton("ULT", 62.dp, if (g.ultReady) Color(0xFFFFB300) else Color(0xFF555555), glow = g.ultReady, onDown = { c.hit(B.ULT) })
                PadButton("BOKUS", 66.dp, Color(0xFF27AE60), onDown = { c.hit(B.JUMP) })
                PadButton("GUYCLI", 74.dp, Color(0xFFC0392B), onDown = { c.hit(B.HEAVY) })
                PadButton("UR", 82.dp, Color(0xFFE74C3C), onDown = { c.hit(B.LIGHT) })
            }
        }
        // pauza
        PadButton(
            "II", 38.dp, Color(0xFF444444),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp),
            onDown = { g.paused = true }
        )
        if (g.paused) Overlay {
            Text("PAUZA", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Button(onClick = { g.paused = false }) { Text("DOWAM ET") }
            OutlinedButton(onClick = { g.toMenu() }) { Text("MENU") }
        }
        if (g.matchResult != 0) Overlay {
            val t = when (g.matchResult) { 1 -> "YENDIN!"; 2 -> "UTULDYN!"; else -> "TENLIK" }
            Text(t, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = if (g.matchResult == 1) Color(0xFFFFE066) else Color(0xFFFF6B6B))
            Button(onClick = { g.startMatch() }) { Text("GAYTADAN") }
            OutlinedButton(onClick = { g.toMenu() }) { Text("MENU") }
        }
    }
}

@Composable
fun Overlay(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
        Surface(color = Color(0xEE101830), shape = RoundedCornerShape(18.dp)) {
            Column(
                Modifier.padding(horizontal = 36.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) { content() }
        }
    }
}

@Composable
fun PadButton(
    label: String, size: Dp, color: Color, modifier: Modifier = Modifier, glow: Boolean = false,
    onDown: () -> Unit, onUp: () -> Unit = {}
) {
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (down) color else color.copy(alpha = 0.6f))
            .border(if (glow) 3.dp else 2.dp, Color.White.copy(alpha = if (glow || down) 1f else 0.5f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    onDown()
                    do {
                        val e = awaitPointerEvent()
                    } while (e.changes.any { it.pressed })
                    down = false
                    onUp()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = if (size >= 60.dp) 13.sp else 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun Joystick(c: Ctl, modifier: Modifier = Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.width / 2f
                fun upd(p: Offset) {
                    var dx = p.x - cx
                    var dy = p.y - cy
                    val len = kotlin.math.sqrt(dx * dx + dy * dy)
                    val lim = r * 0.6f
                    if (len > lim) { dx = dx / len * lim; dy = dy / len * lim }
                    knob = Offset(dx, dy)
                    val nx = dx / lim
                    val ny = -dy / lim
                    c.mx = if (abs(nx) > 0.3f) (if (nx > 0f) 1f else -1f) else 0f
                    c.my = ny
                }
                upd(down.position)
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    upd(ch.position)
                    ch.consume()
                }
                knob = Offset.Zero
                c.mx = 0f; c.my = 0f
            }
        }
    ) {
        val r = min(size.width, size.height) / 2f
        val ctr = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0x33FFFFFF), r, ctr)
        drawCircle(Color(0x88FFFFFF), r, ctr, style = Stroke(3f))
        drawCircle(Color(0xAA7FE3FF), r * 0.38f, ctr + knob)
        drawCircle(Color.White, r * 0.38f, ctr + knob, style = Stroke(3f))
    }
}
