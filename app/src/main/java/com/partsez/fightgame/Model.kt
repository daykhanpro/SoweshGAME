package com.partsez.fightgame

// ---- dugme belgileri ----
object B {
    const val LIGHT = 0
    const val HEAVY = 1
    const val SPIN = 2
    const val RISE = 3
    const val KICK = 4
    const val SLIDE = 5
    const val BEAM = 6
    const val DASH = 7
    const val JUMP = 8
    const val ULT = 9
    const val N = 10
}

class Ctl {
    @JvmField var mx = 0f
    @JvmField var my = 0f
    @JvmField var block = false
    val press = FloatArray(B.N)
    fun hit(b: Int) { press[b] = 0.18f }
    fun take(b: Int): Boolean {
        if (press[b] > 0f) { press[b] = 0f; return true }
        return false
    }
    fun tick(dt: Float) { for (i in press.indices) if (press[i] > 0f) press[i] -= dt }
    fun clear() { mx = 0f; my = 0f; block = false; for (i in press.indices) press[i] = 0f }
}

// kadr kody = sheet*36 + indeks (a=0,b=1,c=2,d=3)
fun cd(s: Char, i: Int) = (s - 'a') * 36 + i
fun fr(s: Char, a: Int, b: Int = a) = IntArray(b - a + 1) { cd(s, a + it) }

class Move(
    val anim: IntArray, val fps: Float, val dmg: Float, val reach: Float, val hits: IntArray,
    val kb: Float = 150f, val stun: Float = 0.3f, val knock: Boolean = false, val launch: Float = 0f,
    val fwd: Float = 0f, val fwdFrom: Int = 0, val fwdTo: Int = -1, val proj: Int = -1,
    val big: Boolean = false, val invFrom: Int = -1, val invTo: Int = -1, val both: Boolean = false,
    val low: Boolean = false, val air: Boolean = false, val hop: Float = 0f,
    val chainAt: Float = 0.55f, val finalKnock: Boolean = false
) {
    val dur: Float get() = anim.size / fps
}

object Mv {
    const val LIGHT = 0
    const val LIGHT2 = 1
    const val LIGHT3 = 2
    const val LIGHT4 = 3
    const val HEAVY = 4
    const val SPIN = 5
    const val RISE = 6
    const val KICK = 7
    const val SLIDE = 8
    const val BEAM = 9
    const val DASH = 10
    const val LUNGE = 11
    const val JATK = 12
    const val DIVEL = 13
    const val ULT = 14
    const val COUNTER = 15
    const val SPINAIR = 16

    val all: Array<Move> = arrayOf(
        Move(fr('d', 12, 17), 18f, 6f, 210f, intArrayOf(2), kb = 110f, stun = 0.28f),
        Move(fr('a', 18, 23), 16f, 8f, 240f, intArrayOf(2), kb = 140f, stun = 0.3f),
        Move(fr('a', 24, 29), 15f, 9f, 230f, intArrayOf(4), kb = 180f, stun = 0.35f, fwd = 520f, fwdFrom = 2, fwdTo = 4),
        Move(fr('a', 30, 33) + fr('a', 35), 13f, 13f, 250f, intArrayOf(2), kb = 380f, stun = 0.7f, knock = true, launch = 250f, proj = 3, big = true),
        Move(fr('d', 18, 23), 14f, 14f, 260f, intArrayOf(4), kb = 300f, stun = 0.55f, knock = true),
        Move(fr('a', 6, 11), 15f, 6f, 230f, intArrayOf(2, 4), kb = 140f, stun = 0.3f, both = true),
        Move(fr('a', 12, 17), 14f, 6f, 200f, intArrayOf(1, 2), kb = 60f, stun = 0.8f, launch = 650f, hop = 620f),
        Move(fr('d', 17) + fr('c', 15, 17), 13f, 7f, 190f, intArrayOf(1), kb = 330f, stun = 0.35f),
        Move(fr('c', 10, 14), 13f, 8f, 210f, intArrayOf(2), kb = 140f, stun = 0.6f, knock = true, low = true, fwd = 620f, fwdFrom = 1, fwdTo = 4),
        Move(fr('b', 12, 17), 12f, 9f, 0f, IntArray(0), proj = 2),
        Move(fr('b', 0, 5), 17f, 0f, 0f, IntArray(0), fwd = 950f, fwdFrom = 1, fwdTo = 3, invFrom = 1, invTo = 3),
        Move(fr('a', 0, 5), 16f, 7f, 250f, intArrayOf(3), kb = 170f, stun = 0.32f, fwd = 480f, fwdFrom = 2, fwdTo = 3),
        Move(fr('c', 6, 9), 14f, 9f, 200f, intArrayOf(2), kb = 200f, stun = 0.35f, air = true),
        Move(fr('b', 27, 29), 12f, 12f, 240f, intArrayOf(0), kb = 320f, stun = 0.6f, knock = true, both = true),
        Move(fr('c', 18, 23) + fr('c', 24, 28), 11f, 7f, 280f, intArrayOf(6, 7, 8, 9, 10), kb = 60f, stun = 0.35f, both = true, invFrom = 0, invTo = 9, finalKnock = true),
        Move(fr('b', 6, 11), 14f, 10f, 220f, intArrayOf(3), kb = 250f, stun = 0.5f, knock = true),
        Move(fr('a', 6, 11), 15f, 7f, 230f, intArrayOf(2, 4), kb = 140f, stun = 0.3f, both = true, air = true)
    )
}

enum class St { INTRO, IDLE, AIR, ATTACK, BLOCK, HURT, FALL, LIE, GETUP, KO, WIN, DIVE }

class Fighter(val who: Int) {
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var face = 1
    var hp = 100f; var hpShow = 100f; var energy = 0f
    var st = St.IDLE; var t = 0f
    var mv: Move? = null; var mvId = -1
    val fired = BooleanArray(12)
    var projFired = false; var connected = false
    var stun = 0f; var blockT = 0f; var blockHit = 0f; var landT = 0f; var invT = 0f
    var combo = 0; var comboT = 0f
    var beamCd = 0f; var dashCd = 0f; var dashDir = 1f
    var chainN = 0; var maxChain = 3
    var jumpLatch = false; var driving = false
    // AI
    var aiT = 0f; var aiMove = 0f; var aiBlock = 0f; var aiFollow = 0f; var reactT = 0f
    val ctl = Ctl()

    fun reset(px: Float, f: Int) {
        x = px; y = 0f; vx = 0f; vy = 0f; face = f
        hp = 100f; hpShow = 100f; st = St.IDLE; t = 0f
        mv = null; mvId = -1; projFired = false; connected = false
        stun = 0f; blockT = 0f; blockHit = 0f; landT = 0f; invT = 0f
        combo = 0; comboT = 0f; beamCd = 0f; dashCd = 0f; chainN = 0
        aiT = 0f; aiMove = 0f; aiBlock = 0f; aiFollow = 0f; reactT = 0f
        ctl.clear()
    }
}

class Proj(var x: Float, var y: Float, val vx: Float, val dmg: Float, val who: Int, val big: Boolean) { var t = 0f }
class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val max: Float, val col: androidx.compose.ui.graphics.Color, val size: Float)
class Ring(val x: Float, val y: Float, val col: androidx.compose.ui.graphics.Color, val rad: Float) { var t = 0f; val max = 0.35f }
class Pop(val text: String, val x: Float, var y: Float, val col: Int) { var t = 0f }
