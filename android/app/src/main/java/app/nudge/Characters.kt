package app.nudge

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The mascots: realistic side-view African animals as translucent spirits of light in the theme colour, drawn in a 100x100 box (facing right,
 * standing on y=90) and gently animated:  they float, breathe, trail mist and shed motes of light.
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

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }

    /** Per animal + theme shaders: a bright translucent core, the dissolving feet and a misty tail trail. */
    private class Look(val core: Shader, val fade: Shader, val trail: Shader, val mane: Shader, val pool: Shader)
    private val looks = HashMap<String, Look>()
    private fun look(who: String, s: Shape, p: Palette) = looks.getOrPut(who + p.id) {
        val b = s.bounds
        val core = if (p.dark) {
            intArrayOf(argb(0.8f, toWhite(p.glowLight, 0.55f)), argb(0.42f, p.glowLight), argb(0.2f, p.glow), argb(0.1f, p.glowDeep))
        } else {
            intArrayOf(argb(0.55f, p.glowLight), argb(0.42f, p.glow), argb(0.26f, p.glow), argb(0.16f, p.glowDeep))
        }
        Look(
            core = RadialGradient(
                b.left + b.width() * 0.62f, b.top + b.height() * 0.4f, b.width() * 0.62f,
                core, floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP,
            ),
            fade = LinearGradient(
                0f, b.bottom - b.height() * 0.42f, 0f, b.bottom,
                intArrayOf(argb(1f, 0), argb(0.12f, 0)), null, Shader.TileMode.CLAMP,
            ),
            trail = LinearGradient(
                b.left + 16f, 0f, b.left - 24f, 0f,
                intArrayOf(argb(0f, p.glowLight), argb(if (p.dark) 0.5f else 0.45f, p.glowLight), argb(0f, p.glowLight)),
                floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP,
            ),
            mane = RadialGradient(
                86f, 38f, 19f, intArrayOf(argb(0.55f, toWhite(p.glowLight, 0.4f)), argb(0.3f, p.glowLight), argb(0f, p.glowLight)),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            ),
            pool = RadialGradient(
                0f, 0f, 16f, intArrayOf(argb(if (p.dark) 0.3f else 0.2f, if (p.dark) p.glowLight else p.glow), argb(0f, p.glow)),
                null, Shader.TileMode.CLAMP,
            ),
        )
    }

    private fun wave(t: Float, period: Float, phase: Float = 0f) = sin((t / period + phase) * 2 * PI).toFloat()
    private fun argb(a: Float, rgb: Int) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)
    private fun toWhite(rgb: Int, f: Float): Int {
        fun ch(shift: Int) = ((rgb shr shift) and 0xFF).let { (it + (255 - it) * f).toInt() } shl shift
        return ch(16) or ch(8) or ch(0)
    }

    private val wisp = Path()
    private val clip = Path()

    /** How far the pre-rendered glow reaches past the animal's outline, in drawing units. */
    private const val PAD = 12f

    /**
     * The blurred, layered parts (aura, translucent body, markings, glowing edge, dissolving feet) don't move, so they
     * are rendered once per animal, theme and size in software and reused every frame; only the mist and light move.
     */
    private class Sprite(val halo: Bitmap, val body: Bitmap)
    private val sprites = LinkedHashMap<String, Sprite>()
    private fun sprite(who: String, s: Shape, p: Palette, k: Float): Sprite {
        val key = "$who/${p.id}/${(k * 100).toInt()}"
        sprites[key]?.let { return it }
        if (sprites.size > 24) sprites.remove(sprites.keys.first())
        val b = s.bounds
        val l = look(who, s, p)
        val bw = ((b.width() + PAD * 2) * k).toInt().coerceAtLeast(1)
        val bh = ((b.height() + PAD * 2) * k).toInt().coerceAtLeast(1)
        val m = Matrix().apply { setTranslate(PAD - b.left, PAD - b.top); postScale(k, k) }
        val body = Path(s.body).apply { transform(m) }
        val bright = if (p.dark) p.glowLight else p.glow
        val pt = Paint(Paint.ANTI_ALIAS_FLAG)

        val halo = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        Canvas(halo).apply {
            pt.maskFilter = BlurMaskFilter(6f * k, BlurMaskFilter.Blur.NORMAL)
            pt.color = argb(if (p.dark) 0.5f else 0.28f, p.glow)
            drawPath(body, pt)
        }

        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            save()
            concat(m)
            pt.maskFilter = null
            pt.shader = l.core
            drawPath(s.body, pt)
            if (who == "lion") { pt.shader = l.mane; drawPath(s.body, pt) }
            pt.shader = null
            pt.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            pt.color = argb(0.55f, 0)
            drawPath(s.dark, pt)
            pt.xfermode = null
            pt.color = argb(0.5f, toWhite(bright, 0.6f))
            drawPath(s.light, pt)
            restore()

            pt.style = Paint.Style.STROKE
            pt.strokeJoin = Paint.Join.ROUND
            pt.maskFilter = BlurMaskFilter(1.6f * k, BlurMaskFilter.Blur.NORMAL)
            pt.strokeWidth = 2.6f * k
            pt.color = argb(0.5f, bright)
            drawPath(body, pt)
            pt.maskFilter = null
            pt.strokeWidth = 0.7f * k
            pt.color = argb(0.85f, toWhite(bright, if (p.dark) 0.75f else 0.35f))
            drawPath(body, pt)
            pt.style = Paint.Style.FILL

            concat(m)
            pt.shader = l.fade
            pt.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            drawRect(b.left - PAD, b.top - PAD, b.right + PAD, b.bottom + PAD, pt)
        }
        return Sprite(halo, bmp).also { sprites[key] = it }
    }

    /** Draws spirit [id] filling a w x h area at animation time [t] seconds; [strength] < 1 makes it fainter. */
    fun draw(c: Canvas, id: String, w: Float, h: Float, t: Float, strength: Float = 1f, p: Palette = Themes.current) {
        val who = resolveForDrawing(id)
        val s = shape(who)
        val b = s.bounds
        val l = look(who, s, p)
        // fit the animal plus its trailing mist into the area, standing near the bottom
        val k = min(w * 0.9f / (b.width() + 16f), h * 0.82f / b.height())
        if (k <= 0f) return
        val sp = sprite(who, s, p, k)
        val pulse = 0.82f + 0.18f * wave(t, 1.8f)
        val bright = if (p.dark) p.glowLight else p.glow
        val dst = RectF(b.left - PAD, b.top - PAD, b.right + PAD, b.bottom + PAD)
        c.save()
        c.translate(w / 2, h * 0.92f + wave(t, 3.2f) * 1.8f * k)
        c.scale(k, k)
        c.translate(-(b.centerX() - 8f), -b.bottom)
        c.scale(1f, 1f + 0.012f * wave(t, 2.6f), b.centerX(), b.bottom)

        bmpPaint.alpha = (255 * pulse * strength).toInt()
        c.drawBitmap(sp.halo, null, dst, bmpPaint)
        bmpPaint.alpha = (255 * (0.92f + 0.08f * wave(t, 2.2f, 0.3f)) * strength).toInt()
        c.drawBitmap(sp.body, null, dst, bmpPaint)

        // wisps of light flowing through the body (fading out before the legs dissolve)
        c.save()
        clip.rewind()
        clip.addRect(b.left, b.top, b.right, b.bottom - b.height() * 0.3f, Path.Direction.CW)
        clip.op(s.body, Path.Op.INTERSECT)
        c.clipPath(clip)
        for (i in 0 until 4) {
            val y = b.top + b.height() * (0.16f + 0.13f * i)
            val drift = (t / 7f + i * 0.17f) % 1f
            wisp.rewind()
            wisp.moveTo(b.left - 4f, y + wave(t, 5f, i * 0.3f) * 2f)
            wisp.cubicTo(
                b.left + b.width() * 0.3f, y - 9f + wave(t, 4.2f, i * 0.2f) * 5f,
                b.left + b.width() * 0.65f, y + 9f + wave(t, 3.7f, i * 0.4f) * 5f,
                b.right + 4f, y + wave(t, 6f, i * 0.1f) * 2f,
            )
            val a = (0.1f + 0.3f * sin(drift * PI).toFloat()) * strength
            wispPaint.strokeWidth = 4f + (i % 2) * 2f
            wispPaint.color = argb(a * 0.35f, toWhite(bright, 0.85f))
            c.drawPath(wisp, wispPaint)
            wispPaint.strokeWidth = 0.4f + (i % 2) * 0.3f
            wispPaint.color = argb(a * (if (p.dark) 0.5f else 0.8f), toWhite(bright, 0.9f))
            c.drawPath(wisp, wispPaint)
        }
        c.restore()

        // mist streaming off behind the animal
        wispPaint.shader = l.trail
        for (i in 0 until 4) {
            val y = b.top + b.height() * (0.28f + 0.12f * i)
            wisp.rewind()
            wisp.moveTo(b.left + 16f, y)
            wisp.cubicTo(
                b.left, y + wave(t, 3.4f, i * 0.25f) * 3f,
                b.left - 10f, y - 4f + wave(t, 2.9f, i * 0.4f) * 4f,
                b.left - 20f, y + 2f + wave(t, 4.1f, i * 0.15f) * 5f,
            )
            for ((width, alpha) in listOf(5f - i to 0.3f, 1.6f - i * 0.25f to 0.8f)) {
                wispPaint.strokeWidth = width
                wispPaint.alpha = (alpha * strength * pulse * 255).toInt()
                c.drawPath(wisp, wispPaint)
            }
        }
        wispPaint.shader = null

        // a pool of mist where it stands
        for (i in 0 until 3) {
            val x = b.left + b.width() * (0.2f + 0.3f * i) + wave(t, 5f, i * 0.33f) * 4f
            paint.shader = l.pool
            paint.alpha = (strength * (0.7f + 0.3f * wave(t, 3f, i * 0.2f)) * 255).toInt()
            c.save()
            c.translate(x, b.bottom)
            c.scale(1f, 0.2f)
            c.drawCircle(0f, 0f, 16f, paint)
            c.restore()
        }
        paint.shader = null

        // motes of light rising off it
        for (i in 0 until 12) {
            val life = ((t / 5f + i * 0.083f) % 1f)
            val x = b.left - 12f + (b.width() + 14f) * ((i * 37 % 89) / 89f) + wave(t, 6f, i * 0.21f) * 3f
            val y = b.bottom - life * (b.height() + 10f)
            val a = sin(life * PI).toFloat() * strength
            val r = 0.35f + (i % 3) * 0.25f
            paint.color = argb(a * 0.22f, bright)
            c.drawCircle(x, y, r * 3f, paint)
            paint.color = argb(a * 0.9f, toWhite(p.glowLight, if (p.dark) 0.6f else 0.3f))
            c.drawCircle(x, y, r, paint)
        }
        c.restore()
    }

    private fun resolveForDrawing(id: String) = if (NAMES.containsKey(id)) id else "badger"
}
