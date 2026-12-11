package app.nudge

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The mascots: African animals painted as spirits of light (res/drawable-nodpi/spirit_*.webp, white light stored in
 * the alpha channel). They are tinted to the theme once, then float, breathe, shimmer and shed motes of light.
 */
object Characters {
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

    private fun res(id: String) = when (id) {
        "lion" -> R.drawable.spirit_lion
        "elephant" -> R.drawable.spirit_elephant
        "giraffe" -> R.drawable.spirit_giraffe
        "cheetah" -> R.drawable.spirit_cheetah
        else -> R.drawable.spirit_badger
    }

    /** The light of one animal: its luminance (0-255) per pixel, plus a blurred aura. */
    private class Light(val w: Int, val h: Int, val lum: IntArray, val aura: Bitmap, val auraX: Float, val auraY: Float)
    private val lights = HashMap<String, Light>()
    private fun light(id: String) = lights.getOrPut(id) {
        val src = BitmapFactory.decodeResource(
            NudgeApp.context.resources, res(id), BitmapFactory.Options().apply { inScaled = false },
        )
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        for (i in px.indices) px[i] = px[i] ushr 24
        val off = IntArray(2)
        val aura = src.extractAlpha(
            Paint().apply { maskFilter = BlurMaskFilter(src.width * 0.045f, BlurMaskFilter.Blur.NORMAL) }, off,
        )
        Light(src.width, src.height, px, aura, off[0].toFloat(), off[1].toFloat()).also { src.recycle() }
    }

    /** The animal tinted for a theme: white-hot where the light is strongest, theme coloured at its soft edges. */
    private val tinted = HashMap<String, Bitmap>()
    private fun tint(id: String, l: Light, p: Palette) = tinted.getOrPut("$id/${p.id}") {
        val out = IntArray(l.lum.size)
        val white = 0xFFFFFF
        for (i in out.indices) {
            val a = l.lum[i]
            if (a == 0) continue
            val f = a / 255f
            out[i] = if (p.dark) {
                argb(min(1f, f * 1.1f), mix(toWhite(p.glow, 0.25f), white, (f * f * 1.2f).coerceAtMost(1f)))
            } else {
                argb(min(1f, f * 1.25f), mix(p.glowDeep, p.glow, f))
            }
        }
        Bitmap.createBitmap(out, l.w, l.h, Bitmap.Config.ARGB_8888)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shimmer = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    private fun wave(t: Float, period: Float, phase: Float = 0f) = sin((t / period + phase) * 2 * PI).toFloat()
    private fun argb(a: Float, rgb: Int) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)
    private fun toWhite(rgb: Int, f: Float) = mix(rgb, 0xFFFFFF, f)
    private fun mix(a: Int, b: Int, f: Float): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return (x + (y - x) * f).toInt().coerceIn(0, 255) shl shift
        }
        return ch(16) or ch(8) or ch(0)
    }

    /** Draws spirit [id] filling a w x h area at animation time [t] seconds; [strength] < 1 makes it fainter. */
    fun draw(c: Canvas, id: String, w: Float, h: Float, t: Float, strength: Float = 1f, p: Palette = Themes.current) {
        val who = if (NAMES.containsKey(id)) id else "badger"
        val l = light(who)
        val body = tint(who, l, p)
        val k = min(w * 0.96f / l.w, h * 0.94f / l.h)
        if (k <= 0f) return
        val pulse = 0.8f + 0.2f * wave(t, 1.8f)
        c.save()
        c.translate(w / 2, h * 0.97f + wave(t, 3.2f) * h * 0.012f)
        c.scale(k, k * (1f + 0.012f * wave(t, 2.6f)))
        c.translate(-l.w / 2f, -l.h.toFloat())

        paint.alpha = 255
        paint.color = argb((if (p.dark) 0.55f else 0.3f) * pulse * strength, p.glow)
        c.drawBitmap(l.aura, l.auraX, l.auraY, paint)
        paint.color = argb(strength, 0xFFFFFF)
        c.drawBitmap(body, 0f, 0f, paint)
        // the light brightens and fades in slow breaths
        shimmer.alpha = (255 * (if (p.dark) 0.22f else 0.12f) * (0.5f + 0.5f * wave(t, 2.4f, 0.3f)) * strength).toInt()
        c.drawBitmap(body, 0f, 0f, shimmer)

        // motes of light rising off it
        paint.style = Paint.Style.FILL
        val bright = if (p.dark) p.glowLight else p.glow
        for (i in 0 until 14) {
            val life = ((t / 5f + i * 0.071f) % 1f)
            val x = l.w * (0.05f + 0.9f * ((i * 37 % 89) / 89f)) + wave(t, 6f, i * 0.21f) * l.w * 0.02f
            val y = l.h * (0.95f - life * 0.9f)
            val a = sin(life * PI).toFloat() * strength
            val r = l.w * (0.003f + (i % 3) * 0.002f)
            paint.color = argb(a * 0.25f, bright)
            c.drawCircle(x, y, r * 3f, paint)
            paint.color = argb(a * 0.9f, toWhite(p.glowLight, if (p.dark) 0.6f else 0.3f))
            c.drawCircle(x, y, r, paint)
        }
        c.restore()
    }
}
