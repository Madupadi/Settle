package app.nudge

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The mascots: African animals made of light (in the theme colour), drawn in code in a 100x100 box (facing right,
 * standing on y=88) and gently animated: they float, breathe, shimmer and shed little sparks.
 */
object Characters {
    private class Shape(val body: Path, val marks: Path, val eyeX: Float, val eyeY: Float)

    private fun oval(l: Float, t: Float, r: Float, b: Float) = Path().apply { addOval(RectF(l, t, r, b), Path.Direction.CW) }
    private fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) =
        Path().apply { addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW) }
    private fun poly(vararg p: Float) = Path().apply {
        moveTo(p[0], p[1]); var i = 2
        while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
        close()
    }
    /** A smooth line through quadratic segments: x0,y0, cx,cy, x1,y1, cx,cy, x2,y2 ... */
    private fun curve(vararg p: Float) = Path().apply {
        moveTo(p[0], p[1]); var i = 2
        while (i + 3 < p.size) { quadTo(p[i], p[i + 1], p[i + 2], p[i + 3]); i += 4 }
    }
    private val strokeMaker = Paint().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun line(p: Path, w: Float) = Path().also { strokeMaker.strokeWidth = w; strokeMaker.getFillPath(p, it) }
    private fun union(vararg ps: Path) = Path(ps[0]).apply { for (i in 1 until ps.size) op(ps[i], Path.Op.UNION) }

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

    private fun build(id: String): Shape = when (id) {
        "lion" -> Shape(
            union(
                rr(18f, 42f, 78f, 68f, 13f), oval(58f, 16f, 98f, 58f), oval(84f, 36f, 99f, 50f),
                rr(22f, 58f, 31f, 88f, 4f), rr(34f, 60f, 42f, 88f, 4f), rr(60f, 60f, 68f, 88f, 4f), rr(70f, 58f, 78f, 88f, 4f),
                line(curve(20f, 47f, 6f, 54f, 8f, 70f), 3.5f), oval(4f, 66f, 13f, 76f),
            ),
            union(
                line(oval(70f, 26f, 95f, 51f), 1.4f),
                line(curve(63f, 24f, 58f, 37f, 63f, 52f), 1.3f), line(curve(69f, 18f, 62f, 36f, 69f, 56f), 1.3f),
                line(curve(78f, 17f, 72f, 20f, 70f, 26f), 1.3f), line(curve(88f, 18f, 92f, 22f, 94f, 30f), 1.3f),
                line(curve(87f, 45f, 91f, 47f, 95f, 45f), 1.2f),
            ),
            88f, 36f,
        )
        "elephant" -> Shape(
            union(
                rr(12f, 30f, 72f, 72f, 22f), oval(58f, 22f, 90f, 58f),
                line(curve(85f, 46f, 97f, 60f, 92f, 84f), 8f),
                rr(18f, 60f, 30f, 90f, 5f), rr(34f, 62f, 45f, 90f, 5f), rr(51f, 62f, 62f, 90f, 5f), rr(63f, 58f, 74f, 90f, 5f),
                line(curve(13f, 40f, 6f, 52f, 8f, 62f), 2.5f),
            ),
            union(
                line(oval(54f, 24f, 75f, 56f), 1.6f),
                line(curve(80f, 54f, 86f, 63f, 96f, 61f), 2.6f),
                line(curve(88f, 62f, 92f, 66f, 89f, 70f), 1f), line(curve(89f, 72f, 93f, 75f, 90f, 79f), 1f),
            ),
            80f, 37f,
        )
        "giraffe" -> Shape(
            union(
                rr(28f, 44f, 72f, 64f, 10f), line(curve(64f, 50f, 74f, 30f, 82f, 11f), 10f),
                oval(75f, 3f, 99f, 16f), poly(78f, 6f, 74f, 2f, 80f, 4f),
                line(curve(81f, 5f, 80f, 2f, 79f, 0f), 1.8f), line(curve(85f, 5f, 85f, 2f, 85f, 0f), 1.8f),
                rr(31f, 58f, 36f, 96f, 2f), rr(39f, 58f, 44f, 96f, 2f), rr(60f, 58f, 65f, 96f, 2f), rr(67f, 56f, 72f, 96f, 2f),
                line(curve(29f, 48f, 24f, 58f, 25f, 68f), 1.8f), oval(22f, 66f, 28f, 73f),
            ),
            union(
                line(oval(33f, 47f, 42f, 53f), 1.2f), line(oval(45f, 46f, 54f, 53f), 1.2f), line(oval(57f, 47f, 65f, 55f), 1.2f),
                line(oval(37f, 55f, 46f, 61f), 1.2f), line(oval(50f, 55f, 58f, 61f), 1.2f),
                line(oval(68f, 34f, 74f, 40f), 1.2f), line(oval(72f, 24f, 78f, 30f), 1.2f), line(oval(75f, 15f, 80f, 20f), 1.1f),
            ),
            88f, 8.5f,
        )
        "cheetah" -> Shape(
            union(
                oval(18f, 42f, 76f, 62f), oval(56f, 39f, 80f, 62f), oval(75f, 33f, 94f, 50f), oval(89f, 39f, 98f, 48f),
                oval(77f, 30f, 84f, 38f),
                rr(25f, 54f, 30f, 88f, 2.5f), rr(34f, 55f, 39f, 88f, 2.5f), rr(62f, 56f, 67f, 88f, 2.5f), rr(70f, 54f, 75f, 88f, 2.5f),
                line(curve(20f, 48f, 4f, 56f, 6f, 38f), 3.5f),
            ),
            union(
                oval(28f, 46f, 31f, 49f), oval(36f, 50f, 39f, 53f), oval(44f, 45f, 47f, 48f), oval(51f, 51f, 54f, 54f),
                oval(58f, 45f, 61f, 48f), oval(66f, 51f, 69f, 54f), oval(33f, 56f, 35.5f, 58.5f), oval(61f, 56f, 63.5f, 58.5f),
                oval(8f, 46f, 10.5f, 48.5f), oval(6f, 40f, 8.5f, 42.5f),
                line(curve(89f, 42f, 90f, 46f, 87f, 50f), 1.2f),
            ),
            88f, 40.5f,
        )
        else -> { // honey badger: low, broad and stocky, with the pale mantle from the crown to the tail and big front claws
            val body = union(
                rr(12f, 46f, 80f, 76f, 14f), oval(64f, 47f, 90f, 71f), oval(82f, 55f, 97f, 68f), oval(71f, 45f, 77f, 51f),
                rr(18f, 64f, 30f, 88f, 4f), rr(33f, 66f, 43f, 88f, 4f), rr(57f, 66f, 67f, 88f, 4f), rr(69f, 64f, 80f, 88f, 4f),
                line(curve(15f, 54f, 7f, 50f, 5f, 43f), 5f),
            )
            val above = Path().apply {
                moveTo(0f, 0f); lineTo(100f, 0f); lineTo(100f, 56f)
                quadTo(88f, 54f, 82f, 60f); quadTo(48f, 62f, 12f, 60f); lineTo(0f, 52f); close()
            }
            val mantle = Path(body).apply { op(above, Path.Op.INTERSECT) }
            Shape(
                body,
                union(
                    mantle,
                    line(curve(70f, 88f, 73f, 90f, 76f, 92f), 1.2f), line(curve(74f, 88f, 77f, 90f, 80f, 91f), 1.2f),
                    line(curve(78f, 87f, 81f, 88f, 84f, 89f), 1.2f),
                ),
                86f, 60f,
            )
        }
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shaderFor: String? = null
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun wave(t: Float, period: Float, phase: Float = 0f) = sin((t / period + phase) * 2 * PI).toFloat()
    private fun argb(a: Float, rgb: Int) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)
    private fun toWhite(rgb: Int, f: Float): Int {
        fun ch(shift: Int) = ((rgb shr shift) and 0xFF).let { (it + (255 - it) * f).toInt() } shl shift
        return ch(16) or ch(8) or ch(0)
    }

    private fun paint(p: Palette) {
        if (shaderFor == p.id) return
        shaderFor = p.id
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, 96f, intArrayOf(p.glowLight or 0xFF000000.toInt(), p.glow or 0xFF000000.toInt(), p.glowDeep or 0xFF000000.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        rimPaint.color = argb(1f, toWhite(p.glowLight, 0.55f))
        markPaint.color = argb(1f, toWhite(p.glowLight, 0.75f))
    }

    /** Draws spirit [id] filling a w x h area at animation time [t] seconds; [strength] < 1 makes it fainter. */
    fun draw(c: Canvas, id: String, w: Float, h: Float, t: Float, strength: Float = 1f, p: Palette = Themes.current) {
        paint(p)
        val s = shape(resolveForDrawing(id))
        val k = min(w, h) / 100f
        val pulse = 0.8f + 0.2f * wave(t, 1.5f)
        c.save()
        c.translate((w - 100 * k) / 2, (h - 100 * k) / 2 + wave(t, 3f) * 2.2f * k - 2f * k)
        c.scale(k, k)
        c.scale(1f, 1f + 0.018f * wave(t, 2.4f), 50f, 88f)

        // mist where it stands
        dotPaint.color = argb(0.22f * strength * pulse, p.glow)
        c.drawOval(14f, 86f, 86f, 94f, dotPaint)

        val glows = if (p.dark) listOf(26f to 0.04f, 16f to 0.08f, 9f to 0.16f, 4f to 0.3f) else listOf(7f to 0.08f, 3.5f to 0.16f)
        for ((width, alpha) in glows) {
            glowPaint.strokeWidth = width
            glowPaint.color = argb(alpha * pulse * strength, p.glow)
            c.drawPath(s.body, glowPaint)
        }
        fillPaint.alpha = (185 * strength).toInt()
        c.drawPath(s.body, fillPaint)
        rimPaint.alpha = (170 * strength * pulse).toInt()
        c.drawPath(s.body, rimPaint)
        markPaint.alpha = ((0.5f + 0.25f * wave(t, 2f, 0.3f)) * 255 * strength).toInt()
        c.drawPath(s.marks, markPaint)

        dotPaint.color = argb(0.45f * strength, p.glowLight)
        c.drawCircle(s.eyeX, s.eyeY, 3.4f, dotPaint)
        dotPaint.color = argb(strength, 0xFFFFFF)
        c.drawCircle(s.eyeX, s.eyeY, 1.6f, dotPaint)

        // sparks drifting up off the light
        for (i in 0 until 11) {
            val life = ((t / 4f + i * 0.137f) % 1f)
            val x = 14f + (i * 37 % 72) + wave(t, 6f, i * 0.21f) * 3f
            val y = 86f - life * 82f
            dotPaint.color = argb(sin(life * PI).toFloat() * 0.8f * strength, p.glowLight)
            c.drawCircle(x, y, 0.8f + (i % 3) * 0.45f, dotPaint)
        }
        c.restore()
    }

    private fun resolveForDrawing(id: String) = if (NAMES.containsKey(id)) id else "badger"
}
