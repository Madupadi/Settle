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

    /**
     * Where the parts of each painting are, as fractions (u from tail to head, v down): the head starts at [headU] and
     * reaches down to [headV]; the tail ends at [tailU]; legs start at [legV]; the front legs are right of [frontU].
     */
    private class Rig(
        val headU: Float, val headV: Float, val tailU: Float, val tailV: Float, val legV: Float, val frontU: Float,
        val torsoU0: Float, val torsoU1: Float, val neck: Boolean = false, val trunk: Boolean = false,
    )
    private val RIGS = mapOf(
        "badger" to Rig(0.72f, 0.55f, 0.22f, 1f, 0.55f, 0.55f, 0.25f, 0.78f),
        "lion" to Rig(0.6f, 0.5f, 0.15f, 0.8f, 0.6f, 0.55f, 0.3f, 0.55f),
        "elephant" to Rig(0.56f, 0.4f, 0.12f, 0.75f, 0.6f, 0.52f, 0.2f, 0.55f, trunk = true),
        "giraffe" to Rig(0.75f, 0.12f, 0.18f, 0.78f, 0.62f, 0.5f, 0.3f, 0.65f, neck = true),
        "cheetah" to Rig(0.8f, 0.45f, 0.2f, 0.7f, 0.55f, 0.52f, 0.25f, 0.72f),
    )
    private const val MX = 24
    private const val MY = 16
    private val verts = FloatArray((MX + 1) * (MY + 1) * 2)

    private fun paint(c: Canvas, b: Bitmap, mesh: FloatArray, p: Paint) =
        c.drawBitmapMesh(b, MX, MY, mesh, 0, null, 0, p)

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val f = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return f * f * (3 - 2 * f)
    }

    /**
     * Warps the painting with a mesh so the spirit breathes, nods its head, swishes its tail, shifts its weight from
     * leg to leg and its strands of fur ripple (plus a swaying neck or a swinging trunk and flapping ears).
     */
    private fun bend(r: Rig, l: Light, t: Float): FloatArray {
        val w = l.w.toFloat()
        val h = l.h.toFloat()
        val step = (t / 2.2f) * 2 * PI.toFloat()
        var i = 0
        for (y in 0..MY) for (x in 0..MX) {
            val u = x / MX.toFloat()
            val v = y / MY.toFloat()
            var dx = 0f
            var dy = 0f
            val leg = smooth(r.legV, r.legV + 0.4f, v)
            // breathing: the chest and back rise and fall
            val torso = smooth(r.torsoU0 - 0.1f, r.torsoU0 + 0.1f, u) * (1 - smooth(r.torsoU1 - 0.07f, r.torsoU1 + 0.07f, u)) *
                (1 - smooth(r.legV - 0.3f, r.legV + 0.1f, v))
            dy -= torso * (0.5f + 0.5f * sin(step * 0.9f)) * 0.014f * h
            // head nods and sniffs, a beat behind the walk
            val head = smooth(r.headU, r.headU + 0.2f, u) * (1 - smooth(r.headV, r.headV + 0.2f, v))
            dy += head * sin(step - 0.6f) * 0.018f * h
            dx += head * (0.5f + 0.5f * sin(step * 2 + 0.4f)) * 0.008f * w
            if (r.neck) {
                // a long neck sways from its base
                val neck = smooth(0.5f, 0.7f, u) * (1 - smooth(0.1f, 0.5f, v))
                dx += neck * sin(step * 0.7f - 0.4f) * 0.025f * w
                dy += neck * sin(step * 0.7f + 1.2f) * 0.008f * h
            }
            if (r.trunk) {
                // the trunk swings, most at its tip; the ears fan
                val trunk = smooth(0.74f, 0.8f, u) * smooth(0.4f, 0.9f, v)
                dx += trunk * sin(step * 0.8f + v * 3) * 0.03f * w
                val ear = smooth(0.48f, 0.56f, u) * (1 - smooth(0.66f, 0.74f, u)) * (1 - smooth(0.35f, 0.55f, v))
                dx -= ear * (0.5f + 0.5f * sin(step * 1.5f)) * 0.014f * w
            }
            // tail swishes
            val tail = (1 - smooth(r.tailU - 0.17f, r.tailU, u)) * (1 - smooth(r.tailV, r.tailV + 0.15f, v))
            dy += tail * sin(step * 1.3f + u * 6) * 0.04f * h
            dx += tail * sin(step * 1.3f + 1.2f) * 0.01f * w
            // legs: front and back pairs shift weight in turn, feet move most
            val front = smooth(r.frontU - 0.05f, r.frontU + 0.05f, u)
            dx += leg * sin(step + front * PI.toFloat()) * 0.022f * w
            dy -= leg * (0.5f + 0.5f * sin(step + front * PI.toFloat() + 1.57f)) * 0.008f * h
            // strands of light ripple along the body
            dx += sin(t * 2.6f + v * 7f + u * 9f) * 0.003f * w
            dy += sin(t * 2.1f + u * 11f) * 0.004f * h * (1 - v)
            verts[i++] = u * w + dx
            verts[i++] = v * h + dy
        }
        return verts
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
        val mesh = bend(RIGS.getValue(who), l, t)
        paint(c, body, mesh, paint)
        // the light brightens and fades in slow breaths
        shimmer.alpha = (255 * (if (p.dark) 0.22f else 0.12f) * (0.5f + 0.5f * wave(t, 2.4f, 0.3f)) * strength).toInt()
        paint(c, body, mesh, shimmer)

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
