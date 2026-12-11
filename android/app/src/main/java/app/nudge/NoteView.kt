package app.nudge

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The pop-up: an animated light-spirit mascot and its note on a square card, with the blurred screen showing all around it.
 * Only a tap on the card dismisses it; the rest of the screen just shows the blurred background.
 */
@SuppressLint("ViewConstructor")
class NoteView(
    context: Context,
    private val text: String,
    character: String,
    private val onGone: () -> kotlin.Unit,
    private val onOpen: () -> kotlin.Unit = {},
) : FrameLayout(context) {
    private val main = Handler(Looper.getMainLooper())
    private val palette = Themes.load(context)
    private val font = ResourcesCompat.getFont(context, R.font.manrope)
    private val sprite = SpiritView(context, character)
    private val typed = TextView(context)
    private val card = LinearLayout(context)
    private var leaving = false
    private var typedCount = 0

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    init {
        setBackgroundColor(Color.argb(if (palette.dark) 80 else 40, 0, 0, 0))
        isClickable = true // swallow taps outside the note; they never dismiss it
        val pad = dp(18f).toInt()
        card.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor((palette.surface and 0xFFFFFF) or 0xF5000000.toInt())
                cornerRadius = dp(24f)
                setStroke(dp(1f).toInt(), palette.outline)
            }
            elevation = dp(16f)
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                outlineSpotShadowColor = palette.glow
                outlineAmbientShadowColor = palette.glow
            }
            isClickable = true
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = "Nudge note. Tap to dismiss."
            setOnClickListener { dismiss() }
        }
        card.addView(sprite, LinearLayout.LayoutParams(dp(220f).toInt(), dp(112f).toInt()))
        typed.apply {
            typeface = font
            fontVariationSettings = "'wght' 600"
            setTextColor(palette.text)
            gravity = Gravity.CENTER
            letterSpacing = -0.01f
            setLineSpacing(0f, 1.05f)
            setAutoSizeTextTypeUniformWithConfiguration(14, 26, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        card.addView(typed, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8f).toInt() })
        val open = TextView(context).apply {
            typeface = font
            fontVariationSettings = "'wght' 600"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            text = "Open my notes"
            gravity = Gravity.CENTER
            setPadding(dp(20f).toInt(), 0, dp(20f).toInt(), 0)
            background = GradientDrawable().apply {
                setColor((palette.accent and 0xFFFFFF) or 0x24000000)
                cornerRadius = dp(20f)
            }
            isClickable = true
            setOnClickListener {
                dismiss()
                onOpen()
            }
        }
        card.addView(open, LinearLayout.LayoutParams(-2, dp(40f).toInt()).apply { topMargin = dp(10f).toInt() })

        val m = resources.displayMetrics
        val side = min(m.widthPixels * 0.78f, dp(360f)).toInt()
        val room = (m.heightPixels - side).coerceAtLeast(0)
        addView(card, LayoutParams(side, side, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = (room * Random.nextDouble(0.2, 0.8)).toInt()
        })
        renderTyped()
        card.visibility = INVISIBLE
        post { enter() }
    }

    private fun renderTyped() {
        val s = SpannableString(text)
        if (typedCount < text.length) {
            s.setSpan(ForegroundColorSpan(Color.TRANSPARENT), typedCount, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        typed.text = s
    }

    private fun enter() {
        val w = width.toFloat()
        val h = height.toFloat()
        val (fx, fy) = when (Random.nextInt(4)) {
            0 -> -w to 0f
            1 -> w to 0f
            2 -> 0f to -h
            else -> 0f to h
        }
        card.translationX = fx
        card.translationY = fy
        card.visibility = VISIBLE
        val slide = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(card, TRANSLATION_X, fx, 0f),
                ObjectAnimator.ofFloat(card, TRANSLATION_Y, fy, 0f),
            )
            duration = 700
            interpolator = DecelerateInterpolator(2f)
        }
        val bounce = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(card, SCALE_X, 0.94f, 1f),
                ObjectAnimator.ofFloat(card, SCALE_Y, 0.94f, 1f),
            )
            duration = 380
            interpolator = OvershootInterpolator(3f)
        }
        AnimatorSet().apply {
            playSequentially(slide, bounce)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { if (!leaving) startTyping() }
            })
            start()
        }
        main.postDelayed(::poke, 10_000)
    }

    private fun startTyping() {
        if (leaving) return
        if (typedCount < text.length) {
            typedCount++
            renderTyped()
            main.postDelayed(::startTyping, 38)
        }
    }

    private fun poke() {
        if (leaving) return
        ObjectAnimator.ofFloat(card, ROTATION, 0f, -5f, 5f, -5f, 5f, -3f, 0f).apply {
            duration = 700
            start()
        }
        ObjectAnimator.ofFloat(sprite, SCALE_X, 1f, 1.2f, 1f).apply { duration = 420; start() }
        ObjectAnimator.ofFloat(sprite, SCALE_Y, 1f, 1.2f, 1f).apply { duration = 420; start() }
    }

    fun dismiss() {
        if (leaving) return
        leaving = true
        main.removeCallbacksAndMessages(null)
        typedCount = text.length
        renderTyped()
        poof()
        sprite.visibility = INVISIBLE
        main.postDelayed({
            ObjectAnimator.ofFloat(card, ALPHA, 1f, 0f).apply {
                duration = 350
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = onGone()
                })
                start()
            }
        }, 900)
    }

    private fun poof() {
        val loc = IntArray(2).also { sprite.getLocationInWindow(it) }
        val me = IntArray(2).also { getLocationInWindow(it) }
        val cx = loc[0] - me[0] + sprite.width / 2f
        val cy = loc[1] - me[1] + sprite.height / 2f
        // the spirit dissolves into sparks of its own light
        val colors = listOf(palette.glowLight, palette.glow, palette.accent, palette.glowDeep).map { it or 0xFF000000.toInt() }
        repeat(18) { i ->
            val size = dp(Random.nextDouble(4.0, 9.0).toFloat()).toInt()
            val p = View(context).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(colors[i % colors.size]) }
            }
            addView(p, LayoutParams(size, size))
            p.x = cx - size / 2
            p.y = cy - size / 2
            val a = i * (2 * Math.PI / 18) + Random.nextDouble(-0.2, 0.2)
            val dist = dp(Random.nextDouble(40.0, 110.0).toFloat())
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(p, X, p.x, p.x + (cos(a) * dist).toFloat()),
                    ObjectAnimator.ofFloat(p, Y, p.y, p.y + (sin(a) * dist).toFloat() - dp(30f)),
                    ObjectAnimator.ofFloat(p, ALPHA, 1f, 0.9f, 0f),
                )
                duration = 900
                interpolator = DecelerateInterpolator()
                start()
            }
        }
    }
}
