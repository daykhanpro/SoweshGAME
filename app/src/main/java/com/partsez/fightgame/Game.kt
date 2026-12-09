package com.partsez.fightgame

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val PH_MENU = 0
private const val PH_INTRO = 1
private const val PH_FIGHT = 2
private const val PH_KO = 3
private const val PH_END = 4
private const val GRAV = 3300f
private const val SPR = 3.0f

private val IDLE_A = IntArray(6) { cd('d', it) }
private val RUN_A = IntArray(6) { cd('d', 6 + it) }
private val DISSOLVE = intArrayOf(cd('a', 28), cd('a', 29), cd('a', 31), cd('a', 32), cd('a', 33), cd('a', 34), cd('a', 35))

class Game(ctx: Context) {
    // ---- UI okaýan ýagdaýlar ----
    var tick by mutableIntStateOf(0)
    var screen by mutableIntStateOf(0)        // 0 menu, 1 oyun
    var paused by mutableStateOf(false)
    var matchResult by mutableIntStateOf(0)   // 0 yok, 1 yendi, 2 utuldy, 3 tenlik
    var ultReady by mutableStateOf(false)
    var diff by mutableIntStateOf(1)

    val P = Fighter(0)
    val E = Fighter(1).also { it.maxChain = 1 }
    val ctl: Ctl get() = P.ctl

    // ---- resurslar ----
    private val ids = arrayOf(
        intArrayOf(R.drawable.pa, R.drawable.pb, R.drawable.pc, R.drawable.pd),
        intArrayOf(R.drawable.ea, R.drawable.eb, R.drawable.ec, R.drawable.ed)
    )
    private val atlas: Array<Array<ImageBitmap>> = Array(2) { w -> Array(4) { s -> load(ctx, ids[w][s]) } }
    private val bg: ImageBitmap = load(ctx, R.drawable.bg)
    private fun load(c: Context, id: Int): ImageBitmap {
        val o = BitmapFactory.Options().apply { inScaled = false }
        return BitmapFactory.decodeResource(c.resources, id, o).asImageBitmap()
    }

    // ---- ekran ölçegleri ----
    private var sw = 1920f
    private var sh = 1080f
    private var u = 1.2f
    private var gY = 960f
    private var arenaW = 1600f
    private var bgS = 1f

    // ---- oyun ýagdaýy ----
    private var phase = PH_MENU
    private var phaseT = 0f
    private var round = 1
    private val wins = intArrayOf(0, 0)
    private var roundTime = 60f
    private var winner = -1
    private var timeoutEnd = false
    private var ac = 0f
    private var hitStop = 0f
    private var shake = 0f
    private val projs = ArrayList<Proj>()
    private val sparks = ArrayList<Spark>()
    private val rings = ArrayList<Ring>()
    private val pops = ArrayList<Pop>()

    private val tp = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    init { toMenu() }

    fun setSize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        sw = w.toFloat(); sh = h.toFloat()
        u = sh / 900f
        arenaW = sw / u
        bgS = max(sw / 1344f, sh / 756f)
        gY = sh - 104f * bgS
        if (screen == 0) toMenu()
    }

    fun toMenu() {
        screen = 0; phase = PH_MENU; matchResult = 0; paused = false; ultReady = false
        P.reset(arenaW * 0.32f, 1); E.reset(arenaW * 0.68f, -1)
        projs.clear(); sparks.clear(); rings.clear(); pops.clear()
    }

    fun startMatch() {
        wins[0] = 0; wins[1] = 0; round = 1; matchResult = 0
        screen = 1; paused = false
        P.energy = 0f; E.energy = 0f
        newRound()
    }

    private fun newRound() {
        P.reset(arenaW * 0.3f, 1); E.reset(arenaW * 0.7f, -1)
        P.st = St.INTRO; E.st = St.INTRO
        projs.clear(); sparks.clear(); rings.clear(); pops.clear()
        phase = PH_INTRO; phaseT = 0f; roundTime = 60f; winner = -1; timeoutEnd = false
    }

    // ================= UPDATE =================
    fun update(dtIn: Float) {
        ac += dtIn
        if (screen == 0) { tick++; return }
        if (paused) { tick++; return }
        shake *= max(0f, 1f - dtIn * 9f)
        updateFx(dtIn)
        if (hitStop > 0f && (phase == PH_FIGHT || phase == PH_KO)) { hitStop -= dtIn; tick++; return }
        val scale = if (phase == PH_KO && phaseT < 1.0f) 0.4f else 1f
        val dt = dtIn * scale
        when (phase) {
            PH_INTRO -> {
                phaseT += dtIn
                P.t += dt; E.t += dt
                if (phaseT >= 2.1f) { phase = PH_FIGHT; P.st = St.IDLE; E.st = St.IDLE; P.t = 0f; E.t = 0f }
            }
            PH_FIGHT -> {
                roundTime -= dt
                ai(E, P, dt)
                step(P, E, dt)
                step(E, P, dt)
                updateProj(dt)
                separate()
                if (P.hp <= 0f || E.hp <= 0f) endRound(false)
                else if (roundTime <= 0f) { roundTime = 0f; endRound(true) }
            }
            PH_KO -> {
                phaseT += dtIn
                P.ctl.clear(); E.ctl.clear()
                step(P, E, dt); step(E, P, dt)
                updateProj(dt)
                if (phaseT > 1.2f) {
                    val w = if (winner == 0) P else if (winner == 1) E else null
                    if (w != null && w.y <= 0f && (w.st == St.IDLE || w.st == St.BLOCK || w.st == St.ATTACK || w.st == St.HURT || w.st == St.AIR)) {
                        w.st = St.WIN; w.t = 0f; w.mv = null; w.vx = 0f
                    }
                }
                if (phaseT > 3.4f) {
                    if (wins[0] >= 2 || wins[1] >= 2) {
                        phase = PH_END
                        matchResult = if (wins[0] > wins[1]) 1 else if (wins[1] > wins[0]) 2 else 3
                    } else { round++; newRound() }
                }
            }
            else -> { P.t += dt; E.t += dt }
        }
        val ur = P.energy >= 100f && phase == PH_FIGHT
        if (ur != ultReady) ultReady = ur
        tick++
    }

    private fun endRound(timeout: Boolean) {
        phase = PH_KO; phaseT = 0f; timeoutEnd = timeout
        winner = if (P.hp > E.hp + 0.01f) 0 else if (E.hp > P.hp + 0.01f) 1 else -1
        if (winner == -1) { wins[0]++; wins[1]++ } else wins[winner]++
        if (timeout && winner >= 0) {
            val l = if (winner == 0) E else P
            l.mv = null; l.st = St.FALL; l.t = 0f; l.y = 1f; l.vy = 500f; l.vx = -l.face * 200f
        }
        projs.clear()
    }

    private fun invul(f: Fighter): Boolean {
        if (f.invT > 0f) return true
        when (f.st) {
            St.LIE, St.GETUP, St.KO -> return true
            St.ATTACK -> {
                val m = f.mv
                if (m != null && m.invFrom >= 0) {
                    val i = (f.t * m.fps).toInt()
                    return i >= m.invFrom && i <= m.invTo
                }
            }
            else -> {}
        }
        return false
    }

    private fun step(f: Fighter, o: Fighter, dt: Float) {
        val c = f.ctl
        c.tick(dt)
        f.t += dt
        f.driving = false
        if (f.comboT > 0f) { f.comboT -= dt; if (f.comboT <= 0f) f.combo = 0 }
        f.beamCd -= dt; f.dashCd -= dt; f.invT -= dt; f.blockHit -= dt; f.landT -= dt
        if (f.hpShow > f.hp) f.hpShow = max(f.hp, f.hpShow - 28f * dt) else f.hpShow = f.hp
        when (f.st) {
            St.IDLE, St.AIR -> free(f, o, dt)
            St.BLOCK -> { f.blockT += dt; f.vx = 0f; if (!c.block) f.st = St.IDLE }
            St.ATTACK -> attack(f, o, dt)
            St.HURT -> if (f.t >= f.stun) f.st = St.IDLE
            St.LIE -> if (f.t >= 0.55f) { f.st = St.GETUP; f.t = 0f; f.invT = 0.25f }
            St.GETUP -> if (f.t >= 0.4f) f.st = St.IDLE
            else -> {}
        }
        physics(f, dt)
    }

    private fun free(f: Fighter, o: Fighter, dt: Float) {
        val c = f.ctl
        val ground = f.y <= 0f && f.vy <= 0f
        if (ground) {
            f.st = St.IDLE
            if (f.landT <= 0f) f.face = if (o.x >= f.x) 1 else -1
            if (c.block) { f.st = St.BLOCK; f.blockT = 0f; f.vx = 0f; return }
            if (c.press[B.ULT] > 0f) {
                c.press[B.ULT] = 0f
                if (f.energy >= 100f) { f.energy = 0f; startMove(f, Mv.ULT); return }
            }
            if (c.press[B.DASH] > 0f && f.dashCd <= 0f) {
                c.press[B.DASH] = 0f; f.dashCd = 0.8f
                f.dashDir = if (c.mx * f.face < -0.3f) -1f else 1f
                startMove(f, Mv.DASH); return
            }
            val up = c.my > 0.65f
            if (!up) f.jumpLatch = false
            if (c.take(B.JUMP) || (up && !f.jumpLatch)) {
                if (up) f.jumpLatch = true
                f.vy = 1300f; f.y = 1f; f.st = St.AIR; f.vx = c.mx * 380f
                return
            }
            if (c.take(B.LIGHT)) { startMove(f, if (c.mx * f.face > 0.4f) Mv.LUNGE else Mv.LIGHT); return }
            if (c.take(B.HEAVY)) { startMove(f, Mv.HEAVY); return }
            if (c.take(B.SPIN)) { startMove(f, Mv.SPIN); return }
            if (c.take(B.RISE)) { startMove(f, Mv.RISE); return }
            if (c.take(B.KICK)) { startMove(f, Mv.KICK); return }
            if (c.take(B.SLIDE)) { startMove(f, Mv.SLIDE); return }
            if (c.take(B.BEAM) && f.beamCd <= 0f) { f.beamCd = 1.3f; startMove(f, Mv.BEAM); return }
            val back = c.mx * f.face < 0f
            f.vx = c.mx * (if (back) 300f else 400f)
        } else {
            f.st = St.AIR
            if (c.take(B.SPIN)) { startMove(f, Mv.SPINAIR); return }
            if (c.take(B.LIGHT)) { startMove(f, Mv.JATK); return }
            if (c.take(B.HEAVY)) { f.st = St.DIVE; f.vy = -1700f; f.vx = f.face * 260f; f.t = 0f; return }
            f.vx += (c.mx * 340f - f.vx) * min(1f, dt * 4f)
        }
    }

    private fun startMove(f: Fighter, id: Int, chain: Boolean = false) {
        val m = Mv.all[id]
        f.mv = m; f.mvId = id; f.st = St.ATTACK; f.t = 0f
        java.util.Arrays.fill(f.fired, false)
        f.projFired = false; f.connected = false
        if (!chain) f.chainN = 0
        if (m.hop > 0f) { f.vy = m.hop; f.y = max(f.y, 1f) }
        if (id == Mv.DIVEL) f.vx = 0f
    }

    private fun endMove(f: Fighter) {
        f.mv = null
        f.st = if (f.y > 0f || f.vy > 0f) St.AIR else St.IDLE
    }

    private fun attack(f: Fighter, o: Fighter, dt: Float) {
        val m = f.mv
        if (m == null) { f.st = St.IDLE; return }
        val idx = (f.t * m.fps).toInt()
        if (idx >= m.anim.size) { endMove(f); return }
        if (m.fwd != 0f && idx >= m.fwdFrom && idx <= m.fwdTo) {
            f.vx = m.fwd * f.face * (if (f.mvId == Mv.DASH) f.dashDir else 1f)
            f.driving = true
        }
        for (h in m.hits) {
            if (idx >= h && h < f.fired.size && !f.fired[h]) {
                f.fired[h] = true
                tryHit(f, o, m, h)
                if (f.st != St.ATTACK) return
            }
        }
        if (m.proj >= 0 && idx >= m.proj && !f.projFired) { f.projFired = true; spawnProj(f, m) }
        val c = f.ctl
        if (f.connected && f.mvId in 0..2 && f.chainN < f.maxChain && f.t >= m.dur * m.chainAt && c.press[B.LIGHT] > 0f) {
            c.press[B.LIGHT] = 0f
            f.chainN++
            startMove(f, f.mvId + 1, true)
        }
    }

    private fun tryHit(f: Fighter, o: Fighter, m: Move, idx: Int) {
        if (invul(o) || o.st == St.KO) return
        val adx = abs(o.x - f.x)
        val dx = (o.x - f.x) * f.face
        val inX = if (m.both) adx <= m.reach + 55f else (dx >= -35f && dx <= m.reach + 55f)
        if (!inX) return
        if (m.low) { if (o.y > 70f) return } else if (abs(o.y - f.y) > 200f) return
        val dir = if (m.both) (if (o.x >= f.x) 1 else -1) else f.face
        val kd = m.knock || (m.finalKnock && idx == m.hits.last())
        connect(f, o, m.dmg, m.kb, m.stun, kd, m.launch, 8f, (f.x + o.x) / 2f, f.y + 150f, dir, false)
        if (m.low) { /* alçak urgy */ }
    }

    private fun connect(
        f: Fighter, o: Fighter, dmg: Float, kb: Float, stun: Float, knock: Boolean, launch: Float,
        gain: Float, hx: Float, hy: Float, dir: Int, proj: Boolean
    ) {
        val blocked = o.st == St.BLOCK && o.face == -dir
        if (blocked) {
            if (o.blockT < 0.16f) {
                val gold = Color(0xFFFFE066)
                burst(hx, hy, gold, 16, 1f); ring(hx, hy, gold, 170f)
                hitStop = 0.14f; shake = 8f
                o.energy = min(100f, o.energy + 15f)
                pops.add(Pop("PARRY!", o.x, o.y + 380f, 0xFFFFE066.toInt()))
                if (!proj) {
                    f.mv = null; f.st = St.HURT; f.t = 0f; f.stun = 0.9f; f.vx = dir * 120f
                    o.blockT = 1f
                    startMove(o, Mv.COUNTER)
                }
            } else {
                val chip = dmg * (if (knock) 0.3f else 0.1f)
                o.hp = max(1f, o.hp - chip)
                o.vx = dir * kb * 0.6f; o.blockHit = 0.22f
                o.energy = min(100f, o.energy + 3f)
                burst(hx, hy, Color(0xFF7FE3FF), 7, 0.6f)
                hitStop = 0.05f; shake = 3f
            }
            return
        }
        val sc = max(0.45f, 1f - 0.08f * f.combo)
        val mul = if (f.who == 1) diffMul() else 1f
        val d = dmg * sc * mul
        o.hp = max(0f, o.hp - d)
        f.energy = min(100f, f.energy + gain)
        o.energy = min(100f, o.energy + d * 0.5f)
        f.combo++; f.comboT = 1.3f; f.connected = true
        hitStop = if (knock) 0.12f else 0.06f
        shake = if (knock) 14f else 6f
        burst(hx, hy, if (f.who == 0) Color(0xFF9BEFFF) else Color(0xFFD08CFF), if (knock) 16 else 9, 1f)
        ring(hx, hy, Color.White, if (knock) 200f else 120f)
        o.face = -dir
        o.mv = null
        val down = knock || launch > 0f || o.y > 0f || o.hp <= 0f
        if (down) {
            o.st = St.FALL; o.t = 0f; o.vy = max(launch, 380f); o.vx = dir * kb; o.y = max(o.y, 1f)
        } else {
            o.st = St.HURT; o.t = 0f; o.stun = stun; o.vx = dir * kb * 0.7f
        }
    }

    private fun spawnProj(f: Fighter, m: Move) {
        val d = if (m.hits.isEmpty()) m.dmg else m.dmg * 0.55f
        projs.add(Proj(f.x + f.face * 150f, f.y + 150f, f.face * (if (m.big) 850f else 1000f), d, f.who, m.big))
    }

    private fun updateProj(dt: Float) {
        var i = projs.size - 1
        while (i >= 0) {
            val p = projs[i]
            p.x += p.vx * dt; p.t += dt
            val a = if (p.who == 0) P else E
            val o = if (p.who == 0) E else P
            var dead = p.x < -120f || p.x > arenaW + 120f
            if (!dead && !invul(o) && o.st != St.KO && abs(p.x - o.x) < 80f && o.y <= p.y && o.y + 320f >= p.y) {
                val dir = if (p.vx > 0f) 1 else -1
                connect(a, o, p.dmg, if (p.big) 340f else 170f, 0.3f, p.big, 0f, 5f, p.x, p.y, dir, true)
                dead = true
            }
            if (dead) projs.removeAt(i)
            i--
        }
    }

    private fun physics(f: Fighter, dt: Float) {
        if (f.y > 0f || f.vy > 0f) {
            f.vy -= GRAV * dt
            f.y += f.vy * dt
            if (f.y <= 0f) { f.y = 0f; land(f) }
        }
        f.x += f.vx * dt
        if (f.y <= 0f && !f.driving && f.st != St.IDLE && f.st != St.AIR) f.vx /= (1f + dt * 9f)
        val lo = 70f
        val hi = arenaW - 70f
        if (f.x < lo) { f.x = lo; if (f.vx < 0f) f.vx = 0f }
        if (f.x > hi) { f.x = hi; if (f.vx > 0f) f.vx = 0f }
    }

    private fun land(f: Fighter) {
        when (f.st) {
            St.DIVE -> {
                f.vy = 0f; f.vx = 0f
                startMove(f, Mv.DIVEL)
                shake = 14f; dust(f.x)
                return
            }
            St.FALL -> {
                f.vx *= 0.45f; f.t = 0f
                f.st = if (f.hp <= 0f || phase == PH_KO) St.KO else St.LIE
                dust(f.x); shake = max(shake, 6f)
            }
            St.AIR -> { f.st = St.IDLE; f.landT = 0.12f; f.vx *= 0.3f }
            St.ATTACK -> { if (f.mv?.air == true) { f.st = St.IDLE; f.mv = null; f.landT = 0.12f } }
            else -> {}
        }
        f.vy = 0f
    }

    private fun separate() {
        if (P.y > 120f || E.y > 120f) return
        for (f in arrayOf(P, E)) {
            if (f.st == St.LIE || f.st == St.GETUP || f.st == St.KO || f.st == St.FALL) return
            if (f.st == St.ATTACK && f.mvId == Mv.DASH) return
        }
        val dx = E.x - P.x
        if (abs(dx) < 85f) {
            val push = (85f - abs(dx)) / 2f
            val s = if (dx >= 0f) 1f else -1f
            P.x -= s * push; E.x += s * push
            P.x = P.x.coerceIn(70f, arenaW - 70f); E.x = E.x.coerceIn(70f, arenaW - 70f)
        }
    }

    // ================= AI =================
    private fun react() = when (diff) { 0 -> 0.55f; 1 -> 0.34f; else -> 0.2f }
    private fun defP() = when (diff) { 0 -> 0.12f; 1 -> 0.32f; else -> 0.55f }
    private fun chainP() = when (diff) { 0 -> 0.2f; 1 -> 0.45f; else -> 0.7f }
    private fun diffMul() = when (diff) { 0 -> 0.7f; 1 -> 1f; else -> 1.2f }

    private fun ai(f: Fighter, o: Fighter, dt: Float) {
        val c = f.ctl
        c.mx = 0f; c.my = 0f; c.block = false
        if (f.st != St.IDLE && f.st != St.AIR && f.st != St.BLOCK) return
        f.aiT -= dt; f.aiBlock -= dt; f.reactT -= dt
        val dist = abs(o.x - f.x)
        val toward = if (o.x >= f.x) 1f else -1f
        if (f.aiFollow > 0f) {
            f.aiFollow -= dt
            if (f.aiFollow <= 0f && Random.nextFloat() < chainP()) c.hit(B.LIGHT)
        }
        if (f.aiBlock > 0f && f.y <= 0f) { c.block = true; return }
        if (f.reactT <= 0f && f.y <= 0f) {
            var danger = o.st == St.ATTACK && dist < 380f
            for (p in projs) if (p.who != f.who && abs(p.x - f.x) < 450f && p.vx * (f.x - p.x) > 0f) danger = true
            if (danger) {
                f.reactT = react()
                if (Random.nextFloat() < defP()) {
                    if (Random.nextFloat() < 0.35f) c.hit(B.JUMP) else { f.aiBlock = 0.45f; c.block = true }
                    return
                }
            }
        }
        if (f.aiT > 0f) { c.mx = f.aiMove; return }
        f.aiT = react() * (0.6f + Random.nextFloat() * 0.8f)
        f.aiMove = 0f
        if (f.energy >= 100f && dist < 330f && Random.nextFloat() < 0.5f) { c.hit(B.ULT); return }
        val r = Random.nextFloat()
        when {
            dist > 560f -> when {
                r < 0.5f -> f.aiMove = toward
                r < 0.68f && f.beamCd <= 0f -> c.hit(B.BEAM)
                r < 0.8f -> { c.mx = toward; c.hit(B.DASH) }
                r < 0.9f -> { c.mx = toward; c.hit(B.JUMP) }
                else -> f.aiMove = toward
            }
            dist > 300f -> when {
                r < 0.35f -> f.aiMove = toward
                r < 0.5f -> { c.mx = toward; c.hit(B.LIGHT); f.aiFollow = 0.3f }
                r < 0.62f -> c.hit(B.SLIDE)
                r < 0.8f && f.beamCd <= 0f -> c.hit(B.BEAM)
                else -> f.aiMove = toward
            }
            else -> when {
                r < 0.28f -> { c.hit(B.LIGHT); f.aiFollow = 0.3f }
                r < 0.42f -> c.hit(B.HEAVY)
                r < 0.55f -> c.hit(B.SPIN)
                r < 0.65f -> c.hit(B.RISE)
                r < 0.75f -> c.hit(B.KICK)
                r < 0.85f -> { f.aiBlock = 0.5f; c.block = true }
                else -> f.aiMove = -toward
            }
        }
    }

    // ================= EFEKTLER =================
    private fun burst(x: Float, y: Float, col: Color, n: Int, power: Float) {
        for (i in 0 until n) {
            if (sparks.size > 90) break
            val a = Random.nextFloat() * 6.2832f
            val s = (300f + Random.nextFloat() * 600f) * power
            val l = 0.25f + Random.nextFloat() * 0.25f
            sparks.add(Spark(x, y, cos(a) * s, sin(a) * s, l, l, col, 6f + Random.nextFloat() * 8f))
        }
    }

    private fun ring(x: Float, y: Float, col: Color, r: Float) { if (rings.size < 12) rings.add(Ring(x, y, col, r)) }

    private fun dust(x: Float) {
        val col = Color(0xFFD8C9A8)
        for (i in 0 until 8) {
            if (sparks.size > 90) break
            val s = if (i % 2 == 0) 1f else -1f
            val l = 0.4f + Random.nextFloat() * 0.2f
            sparks.add(Spark(x, 6f, s * (120f + Random.nextFloat() * 280f), 60f + Random.nextFloat() * 140f, l, l, col, 10f + Random.nextFloat() * 8f))
        }
    }

    private fun updateFx(dt: Float) {
        var i = sparks.size - 1
        while (i >= 0) {
            val s = sparks[i]
            s.x += s.vx * dt; s.y += s.vy * dt; s.vy -= 500f * dt; s.life -= dt
            if (s.life <= 0f) sparks.removeAt(i)
            i--
        }
        i = rings.size - 1
        while (i >= 0) { val r = rings[i]; r.t += dt; if (r.t >= r.max) rings.removeAt(i); i-- }
        i = pops.size - 1
        while (i >= 0) { val p = pops[i]; p.t += dt; p.y += 60f * dt; if (p.t > 1.0f) pops.removeAt(i); i-- }
    }

    // ================= CIZGI =================
    private fun frameOf(f: Fighter): Int {
        val a = ac + f.who * 0.37f
        return when (f.st) {
            St.INTRO -> cd('b', 30 + min(3, (f.t * 4.5f).toInt()))
            St.IDLE ->
                if (f.landT > 0f) cd('c', 4)
                else if (abs(f.vx) > 30f) RUN_A[(a * 13f).toInt() % 6]
                else IDLE_A[(a * 9f).toInt() % 6]
            St.AIR -> when {
                f.vy > 500f -> cd('c', 0)
                f.vy > 100f -> cd('c', 1)
                f.vy > -300f -> cd('c', 2)
                else -> cd('c', 3)
            }
            St.ATTACK -> {
                val m = f.mv
                if (m == null) IDLE_A[0] else m.anim[min((f.t * m.fps).toInt(), m.anim.size - 1)]
            }
            St.DIVE -> cd('b', 26)
            St.BLOCK -> when {
                f.blockHit > 0f -> cd('d', 27)
                f.blockT < 0.06f -> cd('d', 24)
                f.blockT < 0.12f -> cd('d', 25)
                else -> cd('d', 26)
            }
            St.HURT -> if (f.t < 0.15f) cd('d', 31) else cd('d', 32)
            St.FALL -> if (f.vy > 0f) cd('d', 33) else cd('d', 34)
            St.LIE -> cd('d', 35)
            St.GETUP -> if (f.t < 0.13f) cd('b', 21) else if (f.t < 0.26f) cd('b', 22) else cd('b', 23)
            St.KO -> if (f.who == 1) DISSOLVE[min(DISSOLVE.size - 1, (f.t * 3.5f).toInt())] else cd('d', 35)
            St.WIN -> cd('c', 30 + (a * 5f).toInt() % 6)
        }
    }

    private fun DrawScope.drawFighter(f: Fighter) {
        val code = frameOf(f)
        val sheet = code / 36
        val o = (code % 36) * 6
        val tb = FrameData.t[f.who][sheet]
        val fw = tb[o + 2]
        val fh = tb[o + 3]
        if (fw == 0) return
        val k = SPR * u
        val sx = f.x * u
        val sy = gY - f.y * u
        val dx = (sx - tb[o + 4] * k).roundToInt()
        val dy = (sy - tb[o + 5] * k).roundToInt()
        val img = atlas[f.who][sheet]
        val dw = max(1, (fw * k).roundToInt())
        val dh = max(1, (fh * k).roundToInt())
        if (f.face < 0) {
            withTransform({ scale(-1f, 1f, Offset(sx, 0f)) }) {
                drawImage(img, IntOffset(tb[o], tb[o + 1]), IntSize(fw, fh), IntOffset(dx, dy), IntSize(dw, dh), filterQuality = FilterQuality.Medium)
            }
        } else {
            drawImage(img, IntOffset(tb[o], tb[o + 1]), IntSize(fw, fh), IntOffset(dx, dy), IntSize(dw, dh), filterQuality = FilterQuality.Medium)
        }
    }

    private fun DrawScope.drawShadow(f: Fighter) {
        val s = 1f - min(0.7f, f.y / 450f)
        val w = 150f * u * s
        drawOval(Color(0x66000000), Offset(f.x * u - w / 2f, gY - 12f * u), Size(w, 24f * u * s))
    }

    private fun DrawScope.drawProjs() {
        for (p in projs) {
            val sx = p.x * u
            val sy = gY - p.y * u
            val r = (if (p.big) 70f else 38f) * u
            val col = if (p.who == 0) Color(0xFF4FD8FF) else Color(0xFFC060FF)
            val dir = if (p.vx > 0f) -1f else 1f
            drawOval(col.copy(alpha = 0.3f), Offset(sx - r * 1.6f + dir * r * 1.2f, sy - r * 0.7f), Size(r * 3.2f, r * 1.4f))
            drawCircle(col.copy(alpha = 0.55f), r, Offset(sx, sy))
            drawCircle(Color.White, r * 0.5f, Offset(sx, sy))
        }
    }

    private fun DrawScope.drawFx() {
        for (s in sparks) {
            val a = (s.life / s.max).coerceIn(0f, 1f)
            drawCircle(s.col.copy(alpha = a), s.size * u * a + 1f, Offset(s.x * u, gY - s.y * u))
        }
        for (r in rings) {
            val k = r.t / r.max
            drawCircle(r.col.copy(alpha = (1f - k) * 0.8f), r.rad * k * u + 4f, Offset(r.x * u, gY - r.y * u), style = Stroke(width = 6f * (1f - k) * u + 1f))
        }
    }

    private fun DrawScope.txt(s: String, x: Float, y: Float, size: Float, col: Int, align: Paint.Align = Paint.Align.CENTER) {
        val c = drawContext.canvas.nativeCanvas
        tp.textSize = size; tp.textAlign = align
        tp.style = Paint.Style.STROKE; tp.strokeWidth = size * 0.14f; tp.color = 0xFF000000.toInt()
        c.drawText(s, x, y, tp)
        tp.style = Paint.Style.FILL; tp.color = col
        c.drawText(s, x, y, tp)
    }

    private fun hpColor(v: Float) = if (v > 0.5f) Color(0xFF39D86B) else if (v > 0.25f) Color(0xFFFFC53D) else Color(0xFFFF4B4B)

    private fun DrawScope.bar(x: Float, y: Float, w: Float, h: Float, lag: Float, cur: Float, right: Boolean) {
        val r = CornerRadius(h * 0.3f)
        drawRoundRect(Color(0xCC000000), Offset(x - 4f, y - 4f), Size(w + 8f, h + 8f), r)
        val l = lag.coerceIn(0f, 1f) * w
        val c = cur.coerceIn(0f, 1f) * w
        drawRoundRect(Color.White, Offset(if (right) x + w - l else x, y), Size(l, h), r)
        drawRoundRect(hpColor(cur), Offset(if (right) x + w - c else x, y), Size(c, h), r)
    }

    private fun DrawScope.ebar(x: Float, y: Float, w: Float, h: Float, v: Float, right: Boolean) {
        val r = CornerRadius(h * 0.4f)
        drawRoundRect(Color(0x99000000), Offset(x, y), Size(w, h), r)
        val c = (v / 100f).coerceIn(0f, 1f) * w
        val full = v >= 100f
        val col = if (full && (ac * 6f).toInt() % 2 == 0) Color.White else Color(0xFF3DB8FF)
        drawRoundRect(col, Offset(if (right) x + w - c else x, y), Size(c, h), r)
    }

    private fun DrawScope.drawHud() {
        val w = size.width
        val h = size.height
        val m = w * 0.035f
        val bw = w * 0.36f
        val bh = h * 0.05f
        val top = h * 0.085f
        bar(m, top, bw, bh, P.hpShow / 100f, P.hp / 100f, false)
        bar(w - m - bw, top, bw, bh, E.hpShow / 100f, E.hp / 100f, true)
        ebar(m, top + bh + 8f, bw * 0.6f, h * 0.018f, P.energy, false)
        ebar(w - m - bw * 0.6f, top + bh + 8f, bw * 0.6f, h * 0.018f, E.energy, true)
        txt("BATYR", m, top - 10f, h * 0.045f, 0xFFFFFFFF.toInt(), Paint.Align.LEFT)
        txt("GARA JENCI", w - m, top - 10f, h * 0.045f, 0xFFFFFFFF.toInt(), Paint.Align.RIGHT)
        txt(ceil(max(0f, roundTime)).toInt().toString(), w / 2f, top + bh * 0.95f, h * 0.1f, 0xFFFFE066.toInt())
        for (i in 0 until 2) {
            val py = top + bh + h * 0.065f
            drawCircle(if (wins[0] > i) Color(0xFFFFE066) else Color(0x66FFFFFF), h * 0.014f, Offset(m + h * 0.02f + i * h * 0.04f, py))
            drawCircle(if (wins[1] > i) Color(0xFFFFE066) else Color(0x66FFFFFF), h * 0.014f, Offset(w - m - h * 0.02f - i * h * 0.04f, py))
        }
        if (P.combo >= 2) txt("${P.combo} URGY", m, top + bh + h * 0.17f, h * 0.06f, 0xFFFFB347.toInt(), Paint.Align.LEFT)
        if (E.combo >= 2) txt("${E.combo} URGY", w - m, top + bh + h * 0.17f, h * 0.06f, 0xFFFF8080.toInt(), Paint.Align.RIGHT)
        for (p in pops) {
            txt(p.text, p.x * u, gY - p.y * u, h * 0.07f, p.col)
        }
        when (phase) {
            PH_INTRO -> if (phaseT < 1.3f) txt("RAUNT $round", w / 2f, h * 0.42f, h * 0.15f, 0xFFFFFFFF.toInt())
                        else txt("SOWES!", w / 2f, h * 0.42f, h * 0.2f, 0xFFFFE066.toInt())
            PH_KO, PH_END -> txt(if (timeoutEnd) "WAGT GUYDY" else "KO!", w / 2f, h * 0.42f, h * 0.22f, 0xFFFF5050.toInt())
            else -> {}
        }
    }

    fun render(d: DrawScope) {
        with(d) {
            val w = size.width
            val h = size.height
            val bw = 1344f * bgS
            val bh = 756f * bgS
            drawImage(
                bg, dstOffset = IntOffset(((w - bw) / 2f).roundToInt(), (h - bh).roundToInt()),
                dstSize = IntSize(bw.roundToInt() + 1, bh.roundToInt() + 1), filterQuality = FilterQuality.Low
            )
            if (screen == 0) drawRect(Color(0x66000000))
            val sx = if (shake > 0.4f) (Random.nextFloat() - 0.5f) * shake * u * 1.6f else 0f
            val sy = if (shake > 0.4f) (Random.nextFloat() - 0.5f) * shake * u * 1.6f else 0f
            withTransform({ translate(sx, sy) }) {
                drawShadow(P); drawShadow(E)
                val first = if (P.st == St.ATTACK) E else P
                val second = if (first === P) E else P
                drawFighter(first); drawFighter(second)
                drawProjs()
                drawFx()
            }
            if (screen == 1) drawHud()
        }
    }
}
