package app.nudge

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private fun stepped(steps: Int) = TimeInterpolator { t -> floor(t * steps) / steps }

/**
 * The pop-up: a pixel character and its note on a square card, with the blurred screen showing all around it.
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
    private val ink = 0xFF2B2238.toInt()
    private val lilac = 0xFF7A6AA8.toInt()
    private val pixel = ResourcesCompat.getFont(context, R.font.vt323)
    private val sprite = SpriteView(context, character, Characters.EXPRESSIONS.random())
    private val typed = TextView(context)
    private val line = TextView(context)
    private val card = LinearLayout(context)
    private var leaving = false
    private var typedCount = 0

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    init {
        setBackgroundColor(Color.argb(40, 43, 34, 56))
        isClickable = true // swallow taps outside the note; they never dismiss it
        val pad = dp(16f).toInt()
        card.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(0xFFFFF6EE.toInt())
                cornerRadius = dp(6f)
                setStroke(dp(4f).toInt(), ink)
            }
            elevation = dp(12f)
            isClickable = true
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = "Nudge note. Tap to dismiss."
            setOnClickListener { dismiss() }
        }
        card.addView(sprite, LinearLayout.LayoutParams(dp(64f).toInt(), dp(64f).toInt()))
        typed.apply {
            typeface = pixel
            setTextColor(ink)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 0.9f)
            setAutoSizeTextTypeUniformWithConfiguration(14, 30, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        card.addView(typed, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(6f).toInt() })
        line.apply {
            typeface = pixel
            setTextColor(lilac)
            gravity = Gravity.CENTER
            maxLines = 2
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            text = "${Characters.name(character)}: ${Lines.CHEEKY.random()}"
        }
        card.addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6f).toInt() })
        val open = TextView(context).apply {
            typeface = pixel
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            text = "Open my notes"
            gravity = Gravity.CENTER
            setPadding(dp(14f).toInt(), dp(4f).toInt(), dp(14f).toInt(), dp(4f).toInt())
            background = GradientDrawable().apply {
                setColor(0xFFFFE8D6.toInt())
                cornerRadius = dp(4f)
                setStroke(dp(2f).toInt(), ink)
            }
            isClickable = true
            setOnClickListener {
                dismiss()
                onOpen()
            }
        }
        card.addView(open, LinearLayout.LayoutParams(-2, dp(40f).toInt()).apply { topMargin = dp(8f).toInt() })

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
            duration = 560
            interpolator = stepped(8)
        }
        val bounce = ObjectAnimator.ofFloat(card, TRANSLATION_Y, 0f, -dp(22f), 0f, -dp(8f), 0f).apply {
            duration = 420
            interpolator = stepped(6)
        }
        AnimatorSet().apply {
            playSequentially(slide, bounce)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { if (!leaving) startTyping() }
            })
            start()
        }
        main.postDelayed(::poke, 10_000)
        scheduleExpression()
    }

    private fun startTyping() {
        if (leaving) return
        if (typedCount < text.length) {
            typedCount++
            renderTyped()
            main.postDelayed(::startTyping, 38)
        }
    }

    private fun scheduleExpression() {
        main.postDelayed({
            if (!leaving) {
                sprite.set(expression = Characters.EXPRESSIONS.random())
                scheduleExpression()
            }
        }, Random.nextLong(1800, 3600))
    }

    private fun poke() {
        if (leaving) return
        sprite.set(expression = "surprised")
        line.text = "${Characters.name(sprite.character)}: ${Lines.POKES.random()}"
        ObjectAnimator.ofFloat(card, ROTATION, 0f, -5f, 5f, -5f, 5f, -3f, 0f).apply {
            duration = 700
            interpolator = stepped(7)
            start()
        }
        ObjectAnimator.ofFloat(sprite, SCALE_X, 1f, 1.25f, 1f).apply { duration = 300; interpolator = stepped(3); start() }
        ObjectAnimator.ofFloat(sprite, SCALE_Y, 1f, 1.25f, 1f).apply { duration = 300; interpolator = stepped(3); start() }
    }

    fun dismiss() {
        if (leaving) return
        leaving = true
        main.removeCallbacksAndMessages(null)
        typedCount = text.length
        renderTyped()
        line.text = "${Characters.name(sprite.character)}: ${Lines.GOODBYES.random()}"
        poof()
        sprite.visibility = INVISIBLE
        main.postDelayed({
            ObjectAnimator.ofFloat(card, ALPHA, 1f, 0f).apply {
                duration = 300
                interpolator = stepped(4)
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
        val colors = listOf(0xFFFF9FB8, 0xFFFFE27A, 0xFF9BE3A5, 0xFFC4B8EA, 0xFF2B2238).map { it.toInt() }
        val size = dp(8f).toInt()
        repeat(14) { i ->
            val p = View(context).apply { setBackgroundColor(colors[i % colors.size]) }
            addView(p, LayoutParams(size, size))
            p.x = cx - size / 2
            p.y = cy - size / 2
            val a = i * (2 * Math.PI / 14) + Random.nextDouble(-0.2, 0.2)
            val dist = dp(Random.nextDouble(50.0, 90.0).toFloat())
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(p, X, p.x, p.x + (cos(a) * dist).toFloat()),
                    ObjectAnimator.ofFloat(p, Y, p.y, p.y + (sin(a) * dist).toFloat()),
                    ObjectAnimator.ofFloat(p, ALPHA, 1f, 1f, 0f),
                )
                duration = 600
                interpolator = stepped(6)
                start()
            }
        }
    }
}
