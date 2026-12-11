package app.nudge

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The mascots: realistic side-view African animals lit in the theme colour, drawn in a 100x100 box (facing right,
 * standing on y=90) and gently animated: they float, breathe and shed a few sparks of light.
 */
object Characters {
    private class Shape(val body: Path, val light: Path, val dark: Path, val rim: Path, val belly: Path) {
        val bounds = RectF().also { body.computeBounds(it, true) }
    }

    private val NAMES = linkedMapOf(
        "badger" to "Honey Badger",
        "lion" to "Lion",
        "elephant" to "Elephant",
        "giraffe" to "Giraffe",
        "cheetah" to "Cheetah",
    )
    val IDS = NAMES.keys.toList()

    fun name(id: String) = NAMES[id] ?: "Random"
    fun resolve(id: String) = if (NAMES.containsKey(id)) id else IDS[Random.nextInt(IDS.size)]

    private val shapes = HashMap<String, Shape>()
    private fun shape(id: String) = shapes.getOrPut(id) { build(id) }

    private fun shifted(p: Path, dy: Float) = Path(p).apply { transform(Matrix().apply { setTranslate(0f, dy) }) }
    private fun minus(a: Path, b: Path) = Path(a).apply { op(b, Path.Op.DIFFERENCE) }
    private fun clip(a: Path, b: Path) = Path(a).apply { op(b, Path.Op.INTERSECT) }
    /** The part of [p] within [d] of its upper edge. */
    private fun topBand(p: Path, d: Float) = minus(p, shifted(p, d))
    private fun bottomBand(p: Path, d: Float) = minus(p, shifted(p, -d))
    private fun oval(l: Float, t: Float, r: Float, b: Float) = Path().apply { addOval(RectF(l, t, r, b), Path.Direction.CW) }
    private fun rect(l: Float, t: Float, r: Float, b: Float) = Path().apply { addRect(l, t, r, b, Path.Direction.CW) }

    /** Rosettes / patches laid on a jittered grid; [round] = 0 gives squarish giraffe patches. */
    private fun pattern(step: Float, size: Float, round: Float, seed: Int) = Path().apply {
        val rnd = Random(seed)
        var row = 0
        var y = 0f
        while (y < 100f) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < 100f) {
                val s = size * rnd.nextDouble(0.75, 1.15).toFloat()
                val cx = x + rnd.nextDouble(-0.2, 0.2).toFloat() * step
                val cy = y + rnd.nextDouble(-0.2, 0.2).toFloat() * step
                addRoundRect(RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), s * round, s * round, Path.Direction.CW)
                x += step
            }
            y += step * 0.87f; row++
        }
    }

    private fun build(id: String): Shape {
        val body = PathParser.createPathFromPathData(
            when (id) {
                "lion" -> Silhouettes.LION
                "elephant" -> Silhouettes.ELEPHANT
                "giraffe" -> Silhouettes.GIRAFFE
                "cheetah" -> Silhouettes.CHEETAH
                else -> Silhouettes.BADGER
            },
        )
        val empty = Path()
        val (light, dark) = when (id) {
            "badger" -> clip(topBand(body, 11f), rect(0f, 0f, 86f, 100f)) to empty // the pale mantle, crown to tail
            "lion" -> empty to empty
            "giraffe" -> empty to clip(body, pattern(4.4f, 3.5f, 0.25f, 7))
            "cheetah" -> empty to clip(minus(body, rect(88f, 0f, 100f, 100f)), pattern(3.1f, 1.3f, 0.5f, 3))
            else -> empty to empty
        }
        return Shape(body, light, dark, topBand(body, 1.1f), bottomBand(body, 4f))
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shaderFor: String? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val manePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var maneFor: String? = null

    private fun maneShade(p: Palette) {
        if (maneFor == p.id) return
        maneFor = p.id
        manePaint.shader = RadialGradient(
            86f, 38f, 19f, intArrayOf(argb(0.6f, p.glowDeep), argb(0.45f, p.glowDeep), argb(0f, p.glowDeep)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
    }

    private fun wave(t: Float, period: Float, phase: Float = 0f) = sin((t / period + phase) * 2 * PI).toFloat()
    private fun argb(a: Float, rgb: Int) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)
    private fun toWhite(rgb: Int, f: Float): Int {
        fun ch(shift: Int) = ((rgb shr shift) and 0xFF).let { (it + (255 - it) * f).toInt() } shl shift
        return ch(16) or ch(8) or ch(0)
    }

    private fun shade(p: Palette) {
        if (shaderFor == p.id) return
        shaderFor = p.id
        fillPaint.shader = LinearGradient(
            0f, 10f, 0f, 92f,
            intArrayOf(argb(1f, toWhite(p.glowLight, 0.15f)), argb(1f, p.glow), argb(1f, p.glowDeep)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
    }

    /** Draws spirit [id] filling a w x h area at animation time [t] seconds; [strength] < 1 makes it fainter. */
    fun draw(c: Canvas, id: String, w: Float, h: Float, t: Float, strength: Float = 1f, p: Palette = Themes.current) {
        shade(p)
        val who = resolveForDrawing(id)
        val s = shape(who)
        val b = s.bounds
        // fit the animal itself (not its 100x100 box) into the area, standing near the bottom
        val k = min(w * 0.92f / b.width(), h * 0.84f / b.height())
        val pulse = 0.85f + 0.15f * wave(t, 1.8f)
        c.save()
        c.translate(w / 2, h * 0.93f + wave(t, 3.2f) * 1.6f * k)
        c.scale(k, k)
        c.translate(-b.centerX(), -b.bottom)

        paint.style = Paint.Style.FILL
        paint.color = argb((if (p.dark) 0.3f else 0.14f) * strength * pulse, if (p.dark) p.glow else p.glowDeep)
        c.drawOval(b.left + 4f, b.bottom - 2f, b.right - 4f, b.bottom + 3f, paint)

        c.scale(1f, 1f + 0.012f * wave(t, 2.6f), 50f, 90f)
        val glows = if (p.dark) listOf(14f to 0.05f, 8f to 0.1f, 3.5f to 0.22f) else listOf(3f to 0.08f)
        for ((width, alpha) in glows) {
            glowPaint.strokeWidth = width
            glowPaint.color = argb(alpha * pulse * strength, p.glow)
            c.drawPath(s.body, glowPaint)
        }
        fillPaint.alpha = (235 * strength).toInt()
        c.drawPath(s.body, fillPaint)
        paint.color = argb(0.35f * strength, p.glowDeep)
        c.drawPath(s.belly, paint)
        paint.color = argb(0.55f * strength, p.glowDeep)
        c.drawPath(s.dark, paint)
        if (who == "lion") { // the darker mane, fading out over the shoulders
            maneShade(p)
            manePaint.alpha = (255 * strength).toInt()
            c.drawPath(s.body, manePaint)
        }
        paint.color = argb(0.8f * strength, toWhite(p.glowLight, 0.7f))
        c.drawPath(s.light, paint)
        paint.color = argb((0.45f + 0.2f * wave(t, 2.2f, 0.3f)) * strength, toWhite(p.glowLight, 0.6f))
        c.drawPath(s.rim, paint)

        for (i in 0 until 7) {
            val life = ((t / 4.5f + i * 0.143f) % 1f)
            val x = b.left + b.width() * ((i * 41 % 76) / 76f) + wave(t, 6f, i * 0.21f) * 3f
            val y = b.bottom - 2f - life * (b.height() + 8f)
            paint.color = argb(sin(life * PI).toFloat() * 0.7f * strength, p.glowLight)
            c.drawCircle(x, y, 0.7f + (i % 3) * 0.4f, paint)
        }
        c.restore()
    }

    private fun resolveForDrawing(id: String) = if (NAMES.containsKey(id)) id else "badger"
}
