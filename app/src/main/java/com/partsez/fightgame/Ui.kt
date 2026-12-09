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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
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
        // joystigin sagynda: gorag (galkan)
        PadButton(
            58.dp, Color(0xFF2E7DD7),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 196.dp, bottom = 26.dp),
            onDown = { c.block = true }, onUp = { c.block = false }
        ) { icShield() }

        // sagda: diňe 4 dugme (ikon bilen)
        // 1) UR - gylyc: yönekey urgy / kombo (joystik öňe = çozuş urgusy, howada = howa urgusy)
        PadButton(
            86.dp, Color(0xFFE74C3C),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 20.dp),
            onDown = { c.hit(B.LIGHT) }
        ) { icSword() }
        // 2) GÜÝÇLI - ýerde güýçli urgy, howada ýokardan aşak çozuş urgusy
        PadButton(
            72.dp, Color(0xFFC0392B),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 124.dp, bottom = 16.dp),
            onDown = { c.hit(B.HEAVY) }
        ) { icDownStrike() }
        // 3) BÖK + TOGALA - ýerde: böküş (joystik gapdala = togalanyp gaçmak), howada: togalanyp aýlanma urgusy
        PadButton(
            68.dp, Color(0xFF27AE60),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 42.dp, bottom = 118.dp),
            onDown = {
                if (g.P.y > 0f) c.hit(B.SPIN)
                else if (abs(c.mx) > 0.3f) c.hit(B.DASH)
                else c.hit(B.JUMP)
            }
        ) { icJumpRoll() }
        // 4) ÖZEL - ULT taýyn bolsa ULT, bolmasa ok (ýyldyz)
        PadButton(
            64.dp, if (g.ultReady) Color(0xFFFFB300) else Color(0xFF2980B9), glow = g.ultReady,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 134.dp, bottom = 100.dp),
            onDown = { if (g.ultReady) c.hit(B.ULT) else c.hit(B.BEAM) }
        ) { icStar() }

        // pauza
        PadButton(
            38.dp, Color(0xFF444444),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp),
            onDown = { g.paused = true }
        ) { icPause() }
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
    size: Dp, color: Color, modifier: Modifier = Modifier, glow: Boolean = false,
    onDown: () -> Unit, onUp: () -> Unit = {}, icon: DrawScope.() -> Unit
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
        Canvas(Modifier.size(size * 0.54f)) { icon() }
    }
}

// ---- ikonlar (kod bilen çekilýär) ----
private fun DrawScope.pt(x: Float, y: Float) = Offset(size.width * x, size.height * y)

fun DrawScope.icSword() {
    val w = size.minDimension * 0.10f
    drawLine(Color.White, pt(0.22f, 0.78f), pt(0.82f, 0.18f), w * 1.3f, StrokeCap.Round)
    drawLine(Color.White, pt(0.24f, 0.46f), pt(0.54f, 0.76f), w, StrokeCap.Round)
    drawCircle(Color.White, size.minDimension * 0.07f, pt(0.14f, 0.86f))
}

fun DrawScope.icDownStrike() {
    val w = size.minDimension * 0.11f
    drawLine(Color.White, pt(0.5f, 0.06f), pt(0.5f, 0.56f), w, StrokeCap.Round)
    val head = Path().apply {
        moveTo(size.width * 0.24f, size.height * 0.5f)
        lineTo(size.width * 0.76f, size.height * 0.5f)
        lineTo(size.width * 0.5f, size.height * 0.84f)
        close()
    }
    drawPath(head, Color.White)
    drawLine(Color.White, pt(0.1f, 0.95f), pt(0.9f, 0.95f), w * 0.7f, StrokeCap.Round)
}

fun DrawScope.icJumpRoll() {
    val w = size.minDimension * 0.09f
    // ýokary ok
    drawLine(Color.White, pt(0.5f, 0.52f), pt(0.5f, 0.12f), w, StrokeCap.Round)
    drawLine(Color.White, pt(0.5f, 0.1f), pt(0.28f, 0.34f), w, StrokeCap.Round)
    drawLine(Color.White, pt(0.5f, 0.1f), pt(0.72f, 0.34f), w, StrokeCap.Round)
    // togalanma (tegelek ok)
    drawArc(
        Color.White, 20f, 290f, false,
        topLeft = pt(0.16f, 0.5f), size = Size(size.width * 0.68f, size.height * 0.44f),
        style = Stroke(width = w, cap = StrokeCap.Round)
    )
    val tip = Path().apply {
        moveTo(size.width * 0.92f, size.height * 0.62f)
        lineTo(size.width * 0.74f, size.height * 0.5f)
        lineTo(size.width * 0.86f, size.height * 0.78f)
        close()
    }
    drawPath(tip, Color.White)
}

fun DrawScope.icStar() {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val ro = size.minDimension * 0.48f
    val ri = size.minDimension * 0.15f
    val p = Path()
    for (k in 0 until 8) {
        val a = (-90.0 + k * 45.0) * Math.PI / 180.0
        val r = if (k % 2 == 0) ro else ri
        val x = cx + (r * Math.cos(a)).toFloat()
        val y = cy + (r * Math.sin(a)).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, Color.White)
    drawCircle(Color(0xFF222222), size.minDimension * 0.07f, Offset(cx, cy))
}

fun DrawScope.icShield() {
    val p = Path().apply {
        moveTo(size.width * 0.5f, size.height * 0.08f)
        lineTo(size.width * 0.86f, size.height * 0.2f)
        lineTo(size.width * 0.8f, size.height * 0.55f)
        quadraticBezierTo(size.width * 0.7f, size.height * 0.8f, size.width * 0.5f, size.height * 0.93f)
        quadraticBezierTo(size.width * 0.3f, size.height * 0.8f, size.width * 0.2f, size.height * 0.55f)
        lineTo(size.width * 0.14f, size.height * 0.2f)
        close()
    }
    drawPath(p, Color(0x66FFFFFF))
    drawPath(p, Color.White, style = Stroke(width = size.minDimension * 0.09f))
}

fun DrawScope.icPause() {
    val w = size.width * 0.2f
    drawRect(Color.White, pt(0.2f, 0.12f), Size(w, size.height * 0.76f))
    drawRect(Color.White, pt(0.6f, 0.12f), Size(w, size.height * 0.76f))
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
