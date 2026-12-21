package com.kal.hereme.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import com.kal.hereme.core.Severity
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The spectacle. A short, full-screen, non-interactive canvas animation that reacts to a
 * payment with force proportional to its size — a spark, a fiery sword through the
 * number, an acid burst, an explosion, or a lightning cataclysm.
 *
 * Everything is drawn with plain Canvas primitives (paths, gradients, circles) so there
 * are no image assets to ship or scale, and nothing here allocates per frame beyond a few
 * gradients. It draws transparent everywhere except the effect, and the window it lives in
 * passes touches straight through, so the app underneath stays usable while it plays.
 */
class SeverityEffectView(context: Context) : View(context) {

    private var severity: Severity = Severity.SPARK
    private var cx: Float = 0f
    private var cy: Float = 0f
    private var dp: Float = context.resources.displayMetrics.density
    private var progress: Float = 0f
    private var animator: ValueAnimator? = null

    private val rng = Random(System.nanoTime())

    init {
        // A plain View with no background can skip onDraw; this guarantees it runs.
        setWillNotDraw(false)
    }

    // Reused paints — colour and alpha are set per draw call.
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()

    // Pre-rolled randomness, so each play looks a little different but a single play is stable.
    private lateinit var ra: FloatArray
    private lateinit var rb: FloatArray
    private lateinit var rc: FloatArray

    fun configure(severity: Severity, centerX: Float, centerY: Float) {
        this.severity = severity
        this.cx = centerX
        this.cy = centerY
        val n = 40
        ra = FloatArray(n) { rng.nextFloat() }
        rb = FloatArray(n) { rng.nextFloat() }
        rc = FloatArray(n) { rng.nextFloat() }
    }

    fun start(onEnd: () -> Unit) {
        animator?.cancel()
        val duration = when (severity) {
            Severity.SPARK -> 650L
            Severity.SLASH -> 1_050L
            Severity.ACID -> 1_150L
            Severity.BLAST -> 1_150L
            Severity.CATACLYSM -> 1_350L
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = onEnd()
                override fun onAnimationCancel(animation: Animator) = onEnd()
            })
            start()
        }
    }

    fun cancel() {
        animator?.cancel()
        animator = null
    }

    override fun onDraw(canvas: Canvas) {
        when (severity) {
            Severity.SPARK -> drawSpark(canvas, progress)
            Severity.SLASH -> drawSlash(canvas, progress)
            Severity.ACID -> drawAcid(canvas, progress)
            Severity.BLAST -> drawBlast(canvas, progress)
            Severity.CATACLYSM -> drawCataclysm(canvas, progress)
        }
    }

    // --- helpers ---------------------------------------------------------------------

    private fun a(base: Int, f: Float): Int = (base * f.coerceIn(0f, 1f)).toInt()
    private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)
    private fun easeIn(t: Float): Float = t * t
    /** 0 at edges, 1 in the middle of [lo, hi]. */
    private fun window(p: Float, lo: Float, hi: Float): Float {
        if (p <= lo || p >= hi) return 0f
        val mid = (lo + hi) / 2f
        return if (p < mid) (p - lo) / (mid - lo) else (hi - p) / (hi - mid)
    }

    private fun color(base: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base))

    // --- SPARK: a small flick of embers -----------------------------------------------

    private fun drawSpark(canvas: Canvas, p: Float) {
        val count = 10
        val reach = 46f * dp
        for (i in 0 until count) {
            val ang = (i / count.toFloat()) * (2f * Math.PI).toFloat() + ra[i] * 0.6f
            val speed = 0.6f + rb[i] * 0.4f
            val d = easeOut((p / speed).coerceIn(0f, 1f)) * reach
            val px = cx + cos(ang) * d
            val py = cy + sin(ang) * d
            val fade = (1f - p) * (1f - p)
            fill.color = color(if (i % 2 == 0) HOT else ORANGE, a(255, fade))
            canvas.drawCircle(px, py, max(1.2f * dp, 3f * dp * fade), fill)
        }
    }

    // --- SLASH: a fiery sword cuts the number -----------------------------------------

    private fun drawSlash(canvas: Canvas, p: Float) {
        val len = max(width * 0.42f, 150f * dp)
        val ang = -0.32f // gentle down-right diagonal
        val dx = cos(ang)
        val dy = -sin(ang)
        val x1 = cx - dx * len
        val y1 = cy - dy * len
        val x2 = cx + dx * len
        val y2 = cy + dy * len

        // A faint dark veil so the fire reads, fading in and out fast.
        fill.color = color(Color.BLACK, a(90, window(p, 0f, 1f)))
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)

        // The glowing cut, revealed behind the blade.
        val reveal = easeOut((p / 0.45f).coerceIn(0f, 1f))
        val cutFade = if (p < 0.75f) 1f else (1f - p) / 0.25f
        val lineAlpha = a(255, reveal.coerceAtMost(1f) * cutFade)
        if (lineAlpha > 0) {
            val mx = x1 + (x2 - x1) * reveal
            val my = y1 + (y2 - y1) * reveal
            strokeLine(canvas, x1, y1, mx, my, 9f * dp, color(DEEP, a(160, cutFade.toFloat() * reveal)))
            strokeLine(canvas, x1, y1, mx, my, 5f * dp, color(ORANGE, lineAlpha))
            strokeLine(canvas, x1, y1, mx, my, 2f * dp, color(HOT, lineAlpha))
        }

        // The blade sweeping along the cut.
        val bladeT = (p / 0.45f)
        if (bladeT in 0f..1.25f) {
            val tip = bladeT.coerceIn(0f, 1f)
            val tx = x1 + (x2 - x1) * tip
            val ty = y1 + (y2 - y1) * tip
            val bladeLen = len * 0.95f
            val bx = tx - dx * bladeLen
            val by = ty - dy * bladeLen
            val fade = if (bladeT < 1f) 1f else (1.25f - bladeT) / 0.25f
            strokeLine(canvas, bx, by, tx, ty, 16f * dp, color(ORANGE, a(120, fade)))
            strokeLine(canvas, bx, by, tx, ty, 8f * dp, color(HOT, a(220, fade)))
            strokeLine(canvas, bx, by, tx, ty, 3f * dp, color(Color.WHITE, a(255, fade)))
            // hilt
            fill.color = color(DEEP, a(255, fade))
            canvas.drawCircle(bx, by, 7f * dp, fill)
        }

        // Embers rising off the cut.
        if (p > 0.25f) {
            val count = 16
            for (i in 0 until count) {
                val along = ra[i]
                val ex = x1 + (x2 - x1) * along
                val ey0 = y1 + (y2 - y1) * along
                val life = ((p - 0.25f) / 0.7f - rb[i] * 0.4f).coerceIn(0f, 1f)
                if (life <= 0f) continue
                val rise = life * 70f * dp
                val sway = sin((life * 6f) + i) * 8f * dp
                val ex2 = ex + sway
                val ey2 = ey0 - rise
                fill.color = color(if (i % 3 == 0) HOT else ORANGE, a(230, (1f - life)))
                canvas.drawCircle(ex2, ey2, max(1.5f * dp, 4f * dp * (1f - life)), fill)
            }
        }
    }

    // --- ACID: a corrosive burst that dissolves the number ----------------------------

    private fun drawAcid(canvas: Canvas, p: Float) {
        val reach = max(width * 0.30f, 120f * dp)

        // Expanding wobbly splash.
        val splashP = (p / 0.4f).coerceIn(0f, 1f)
        val r = easeOut(splashP) * reach
        if (r > 1f) {
            glow.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(color(ACID_LT, a(235, 1f - p * 0.4f)), color(ACID, a(200, 1f - p * 0.4f)), color(ACID_DK, 0)),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
            blob(canvas, cx, cy, r, 10, 0.12f, glow)
            glow.shader = null
        }

        // Blobs flung out, arcing down.
        val count = 14
        for (i in 0 until count) {
            val ang = (i / count.toFloat()) * (2f * Math.PI).toFloat() + ra[i]
            val sp = 0.5f + rb[i] * 0.6f
            val t = (p / sp).coerceIn(0f, 1f)
            val d = easeOut(t) * reach * (0.6f + rc[i] * 0.6f)
            val bx = cx + cos(ang) * d
            val by = cy + sin(ang) * d + t * t * 60f * dp
            fill.color = color(if (i % 2 == 0) ACID else ACID_LT, a(230, 1f - t))
            canvas.drawCircle(bx, by, max(2f * dp, (5f + rc[i] * 5f) * dp * (1f - t)), fill)
        }

        // Drips corroding downward.
        if (p > 0.3f) {
            val drips = 7
            for (i in 0 until drips) {
                val dxp = cx + (ra[i] - 0.5f) * reach * 1.1f
                val top = cy + (rb[i] - 0.5f) * 20f * dp
                val grow = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                val dl = grow * (60f + rc[i] * 70f) * dp
                val headY = top + dl
                stroke.color = color(ACID, a(210, 1f - p * 0.3f))
                stroke.strokeWidth = (2f + rc[i] * 2f) * dp
                canvas.drawLine(dxp, top, dxp, headY, stroke)
                fill.color = color(ACID_LT, a(235, 1f - grow * 0.5f))
                canvas.drawCircle(dxp, headY, (3f + rc[i] * 2.5f) * dp, fill)
            }
        }

        // Sizzle bubbles near the centre.
        val count2 = 12
        for (i in 0 until count2) {
            val life = (p - rb[i] * 0.5f).coerceIn(0f, 1f)
            if (life <= 0f) continue
            val ang = ra[i] * 6.28f
            val d = ra[i] * reach * 0.5f
            val sx = cx + cos(ang) * d
            val sy = cy + sin(ang) * d - life * 20f * dp
            stroke.color = color(ACID_LT, a(200, (1f - life)))
            stroke.strokeWidth = 1.5f * dp
            canvas.drawCircle(sx, sy, max(1f * dp, 3f * dp * (1f - life)), stroke)
        }
    }

    // --- BLAST: a four-digit explosion -------------------------------------------------

    private fun drawBlast(canvas: Canvas, p: Float) {
        val reach = max(width * 0.42f, 170f * dp)

        // Opening flash.
        if (p < 0.14f) {
            fill.color = color(Color.WHITE, a(150, 1f - p / 0.14f))
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        }

        // Fireball.
        val ballP = (p / 0.35f).coerceIn(0f, 1f)
        val r = easeOut(ballP) * reach * 0.75f
        if (r > 1f) {
            val fade = 1f - (p - 0.2f).coerceAtLeast(0f) / 0.8f
            glow.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(
                    color(Color.WHITE, a(255, fade)),
                    color(HOT, a(255, fade)),
                    color(ORANGE, a(230, fade)),
                    color(RED, a(180, fade)),
                    color(RED, 0),
                ),
                floatArrayOf(0f, 0.25f, 0.55f, 0.8f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, glow)
            glow.shader = null
        }

        // Shockwave ring.
        val ringP = (p / 0.7f).coerceIn(0f, 1f)
        if (ringP > 0.05f) {
            stroke.color = color(Color.WHITE, a(180, 1f - ringP))
            stroke.strokeWidth = max(2f * dp, 10f * dp * (1f - ringP))
            canvas.drawCircle(cx, cy, easeOut(ringP) * reach, stroke)
        }

        // Debris flung out with gravity.
        val count = 22
        for (i in 0 until count) {
            val ang = (i / count.toFloat()) * 6.28f + ra[i] * 0.5f
            val sp = 0.55f + rb[i] * 0.5f
            val t = (p / sp).coerceIn(0f, 1f)
            val d = easeOut(t) * reach * (0.7f + rc[i] * 0.6f)
            val bx = cx + cos(ang) * d
            val by = cy + sin(ang) * d + t * t * 90f * dp
            fill.color = color(if (i % 3 == 0) HOT else if (i % 3 == 1) ORANGE else DEEP, a(240, 1f - t))
            canvas.drawCircle(bx, by, max(1.5f * dp, (3f + rc[i] * 4f) * dp * (1f - t)), fill)
        }

        // Smoke rising late.
        if (p > 0.4f) {
            for (i in 0 until 6) {
                val t = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
                val sx = cx + (ra[i] - 0.5f) * reach * 0.8f
                val sy = cy - t * 90f * dp
                fill.color = color(SMOKE, a(90, (1f - t) * 0.8f))
                canvas.drawCircle(sx, sy, (20f + rc[i] * 20f) * dp * (0.4f + t), fill)
            }
        }
    }

    // --- CATACLYSM: lightning strike that shatters the number -------------------------

    private fun drawCataclysm(canvas: Canvas, p: Float) {
        // White flash at the strike.
        if (p < 0.2f) {
            val f = window(p, 0f, 0.2f)
            fill.color = color(Color.WHITE, a(200, f))
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        }

        // The bolt, flickering down onto the number.
        if (p < 0.4f) {
            val flick = if (((p * 60).toInt()) % 2 == 0) 1f else 0.4f
            val fade = 1f - (p / 0.4f)
            drawBolt(canvas, cx + (ra[0] - 0.5f) * 40f * dp, 0f, cx, cy, color(ICE, a(230, fade * flick)), 10f * dp)
            drawBolt(canvas, cx + (ra[0] - 0.5f) * 40f * dp, 0f, cx, cy, color(BLUE, a(255, fade * flick)), 5f * dp)
            drawBolt(canvas, cx + (ra[0] - 0.5f) * 40f * dp, 0f, cx, cy, color(Color.WHITE, a(255, fade * flick)), 2f * dp)
        }

        // Shards flying out from the number and falling.
        if (p > 0.15f) {
            val t = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
            val reach = max(width * 0.38f, 150f * dp)
            val count = 12
            for (i in 0 until count) {
                val ang = (i / count.toFloat()) * 6.28f + ra[i] * 0.4f
                val d = easeOut(t) * reach * (0.5f + rb[i] * 0.7f)
                val sx = cx + cos(ang) * d
                val sy = cy + sin(ang) * d + t * t * 120f * dp
                val rot = (rc[i] - 0.5f) * 10f * t
                val size = (10f + rc[i] * 12f) * dp
                drawShard(canvas, sx, sy, size, rot, color(ICE, a(220, 1f - t)))
            }
        }

        // Crackling arcs early on.
        if (p in 0.2f..0.55f) {
            val f = window(p, 0.2f, 0.55f)
            for (i in 0 until 4) {
                val ang1 = ra[i] * 6.28f
                val ang2 = rb[i] * 6.28f
                val r = 80f * dp
                drawBolt(
                    canvas,
                    cx + cos(ang1) * r, cy + sin(ang1) * r,
                    cx + cos(ang2) * r, cy + sin(ang2) * r,
                    color(BLUE, a(200, f)), 2.5f * dp,
                )
            }
        }
    }

    // --- primitives ------------------------------------------------------------------

    private fun strokeLine(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, col: Int) {
        stroke.color = col
        stroke.strokeWidth = w
        stroke.strokeCap = Paint.Cap.ROUND
        c.drawLine(x1, y1, x2, y2, stroke)
    }

    /** A rough, wobbly circle — for organic splashes. */
    private fun blob(c: Canvas, x: Float, y: Float, r: Float, points: Int, wobble: Float, paint: Paint) {
        path.reset()
        for (i in 0..points) {
            val ang = (i / points.toFloat()) * 6.28f
            val rr = r * (1f + sin(ang * 3f + ra[i % ra.size] * 6f) * wobble)
            val px = x + cos(ang) * rr
            val py = y + sin(ang) * rr
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        c.drawPath(path, paint)
    }

    /** A jagged lightning segment from (x1,y1) to (x2,y2). */
    private fun drawBolt(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, col: Int, w: Float) {
        path.reset()
        path.moveTo(x1, y1)
        val steps = 7
        val nx = -(y2 - y1)
        val ny = (x2 - x1)
        val nlen = max(1f, hypot(nx, ny))
        for (i in 1 until steps) {
            val t = i / steps.toFloat()
            val mxp = x1 + (x2 - x1) * t
            val myp = y1 + (y2 - y1) * t
            val j = (ra[(i * 3) % ra.size] - 0.5f) * 36f * dp
            path.lineTo(mxp + nx / nlen * j, myp + ny / nlen * j)
        }
        path.lineTo(x2, y2)
        stroke.color = col
        stroke.strokeWidth = w
        stroke.strokeCap = Paint.Cap.ROUND
        c.drawPath(path, stroke)
    }

    /** A sharp triangular glass shard. */
    private fun drawShard(c: Canvas, x: Float, y: Float, size: Float, rot: Float, col: Int) {
        path.reset()
        val ca = cos(rot)
        val sa = sin(rot)
        val pts = floatArrayOf(0f, -size, size * 0.6f, size * 0.5f, -size * 0.6f, size * 0.5f)
        var i = 0
        while (i < pts.size) {
            val lx = pts[i]
            val ly = pts[i + 1]
            val rx = x + lx * ca - ly * sa
            val ryp = y + lx * sa + ly * ca
            if (i == 0) path.moveTo(rx, ryp) else path.lineTo(rx, ryp)
            i += 2
        }
        path.close()
        fill.color = col
        c.drawPath(path, fill)
        stroke.color = color(Color.WHITE, Color.alpha(col))
        stroke.strokeWidth = 1.5f * dp
        c.drawPath(path, stroke)
    }

    private companion object {
        // Fire
        const val HOT = 0xFFFFF59D.toInt()
        const val ORANGE = 0xFFFF6D00.toInt()
        const val DEEP = 0xFFBF360C.toInt()
        const val RED = 0xFFD50000.toInt()
        const val SMOKE = 0xFF37474F.toInt()
        // Acid
        const val ACID = 0xFF76FF03.toInt()
        const val ACID_LT = 0xFFCCFF90.toInt()
        const val ACID_DK = 0xFF33691E.toInt()
        // Lightning
        const val ICE = 0xFFE1F5FE.toInt()
        const val BLUE = 0xFF40C4FF.toInt()
    }
}
