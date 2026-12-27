package app.schwa.voice.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import app.schwa.voice.R
import kotlin.math.abs
import kotlin.math.sin

/** HOLDING is listening for as long as a finger stays on the bubble. */
enum class BubbleMode { IDLE, LISTENING, HOLDING, WORKING, UNDO }

/**
 * The floating voice button. Idle it is a small circle with the app's ə. While listening it
 * stretches into a pill with sound waves, and cancel and done slide out from behind it. While it
 * is held down there is only the pill, because letting go is what finishes.
 */
@SuppressLint("ViewConstructor")
class BubbleView(
    context: Context,
    private val level: () -> Float,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onStart()
        fun onHold()
        /** The finger left so soon that it was a slow tap: carry on listening without it. */
        fun onHoldTooShort()
        fun onHoldEnd()
        fun onDone()
        fun onCancel()
        fun onUndo()
        fun onDrag(dx: Float, dy: Float)
        fun onDrop()
        fun onWidthChange()
    }

    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    // Room around the shapes for their shadow.
    private val margin = dp(4f)
    private val pillWidth = dp(120f)
    private val pillHeight = dp(52f)
    private val buttonSize = dp(44f)
    private val gap = dp(7f)

    val fullHeight = (pillHeight + 2 * margin).toInt()

    private fun widthOf(mode: BubbleMode) = when (mode) {
        BubbleMode.IDLE, BubbleMode.UNDO -> fullHeight
        BubbleMode.HOLDING, BubbleMode.WORKING -> (pillWidth + 2 * margin).toInt()
        BubbleMode.LISTENING -> (pillWidth + 2 * (buttonSize + gap + margin)).toInt()
    }

    /** How wide the window has to be now. While shrinking it stays wide until the animation ends. */
    var fullWidth = widthOf(BubbleMode.IDLE)
        private set

    /** The side of the screen the bubble sits on. It grows away from that side. */
    var isOnLeft = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var mode = BubbleMode.IDLE
        set(value) {
            if (value == field) return
            startStretch = stretch
            startSpread = spread
            previous = field
            field = value
            if (value.isListening && !previous.isListening) levels.fill(0f)
            contentDescription = context.getString(when (value) {
                BubbleMode.IDLE -> R.string.start_speaking
                BubbleMode.LISTENING -> R.string.listening_tap_to_finish
                BubbleMode.HOLDING -> R.string.bubble_hold
                BubbleMode.WORKING -> R.string.writing_it_down
                BubbleMode.UNDO -> R.string.undo
            })
            animator.cancel()
            time = 0f
            fullWidth = maxOf(fullWidth, widthOf(value))
            requestLayout()
            if (isAttachedToWindow) animator.start() else settle()
        }

    // The animation runs from the shape the bubble had when its mode changed to the new one.
    private var previous = BubbleMode.IDLE
    private var time = 1f
    private var startStretch = 0f
    private var startSpread = 0f
    private val ease = PathInterpolator(0.3f, 0f, 0.1f, 1f)

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 340
        interpolator = LinearInterpolator()
        addUpdateListener {
            time = it.animatedValue as Float
            if (time >= 1f) settle() else invalidate()
        }
    }

    private fun settle() {
        time = 1f
        invalidate()
        if (fullWidth == widthOf(mode)) return
        fullWidth = widthOf(mode)
        requestLayout()
        listener.onWidthChange()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(hold)
        isHolding = false
        animator.cancel()
        settle()
    }

    private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

    /** Whatever grows out last goes back in first. */
    private fun step(from: Float, to: Float, isEarly: Boolean): Float {
        val delay = if (isEarly) 0f else 0.2f
        return mix(from, to, ease.getInterpolation(((time - delay) / 0.8f).coerceIn(0f, 1f)))
    }

    private val BubbleMode.isListening get() = this == BubbleMode.LISTENING || this == BubbleMode.HOLDING
    private val BubbleMode.hasWaves get() = isListening || this == BubbleMode.WORKING

    /** 0 is a circle, 1 is the full pill. */
    private val stretch: Float
        get() {
            val end = if (mode.hasWaves) 1f else 0f
            return step(startStretch, end, isEarly = end > startStretch)
        }

    /** 0 hides cancel and done behind the pill, 1 puts them beside it. */
    private val spread: Float
        get() {
            val end = if (mode == BubbleMode.LISTENING) 1f else 0f
            return step(startSpread, end, isEarly = end < startSpread)
        }

    private val levels = FloatArray(17)
    private var lastSample = 0L

    private fun shape(color: Long) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toInt()
        setShadowLayer(dp(3f), 0f, dp(1f), 0x40000000)
    }
    private val red = shape(0xFFB8382F)
    private val blue = shape(0xFF2A5EBD)
    private val base = shape(0)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(3f)
    }

    private fun icon(id: Int) = context.getDrawable(id)!!.mutate()
    private val schwa = icon(R.drawable.ic_schwa)
    private val undo = icon(R.drawable.ic_undo)
    private val close = icon(R.drawable.ic_x).apply { setTint(Color.WHITE) }
    private val check = icon(R.drawable.ic_check).apply { setTint(Color.WHITE) }

    /** Follows the app's theme. Cancel and done keep their own colours in both. */
    var isDark = false
        set(value) {
            field = value
            applyTheme()
            invalidate()
        }

    init {
        applyTheme()
    }

    private fun applyTheme() {
        val accent = (if (isDark) 0xFFD9745D else 0xFFB4523F).toInt()
        base.color = (if (isDark) 0xFF26221C else 0xFFFBF7EE).toInt()
        edge.color = if (isDark) 0x33EFE9DD else 0x2426221C
        wave.color = accent
        schwa.setTint(accent)
        undo.setTint((if (isDark) 0xFFEFE9DD else 0xFF26221C).toInt())
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(fullWidth, fullHeight)

    override fun onDraw(canvas: Canvas) {
        val shift = (buttonSize + gap) * spread
        val bodyWidth = mix(pillHeight, pillWidth, stretch)
        val left = if (isOnLeft) margin + shift else width - margin - shift - bodyWidth
        val right = left + bodyWidth

        if (shift > 0f) {
            drawButton(canvas, left - shift + buttonSize / 2, red, close)
            drawButton(canvas, right + shift - buttonSize / 2, blue, check)
        }
        val corner = mix(pillHeight / 2, dp(21f), stretch)
        canvas.drawRoundRect(left, margin, right, height - margin, corner, corner, base)
        canvas.drawRoundRect(left, margin, right, height - margin, corner, corner, edge)

        if (mode.isListening) sampleLevel()
        if (previous.hasWaves && mode.hasWaves) {
            drawWaves(canvas, left, bodyWidth, 1f)
        } else {
            drawContent(canvas, previous, left, bodyWidth, 1f - time / 0.4f)
            drawContent(canvas, mode, left, bodyWidth, (time - 0.3f) / 0.5f)
        }
        if (mode.hasWaves) postInvalidateOnAnimation()
    }

    private fun drawContent(canvas: Canvas, mode: BubbleMode, left: Float, bodyWidth: Float, opacity: Float) {
        if (opacity <= 0f) return
        val alpha = opacity.coerceAtMost(1f)
        val middle = left + bodyWidth / 2
        when (mode) {
            BubbleMode.IDLE -> drawIcon(canvas, middle, schwa, 30f, alpha)
            BubbleMode.UNDO -> drawIcon(canvas, middle, undo, 22f, alpha)
            else -> drawWaves(canvas, left, bodyWidth, alpha)
        }
    }

    private fun drawButton(canvas: Canvas, x: Float, fill: Paint, icon: Drawable) {
        canvas.drawCircle(x, height / 2f, buttonSize / 2, fill)
        canvas.drawCircle(x, height / 2f, buttonSize / 2, edge)
        drawIcon(canvas, x, icon, 20f, 1f)
    }

    private fun drawIcon(canvas: Canvas, x: Float, icon: Drawable, size: Float, alpha: Float) {
        val y = height / 2f
        val half = dp(size) / 2 * mix(0.7f, 1f, alpha)
        icon.setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
        icon.alpha = (255 * alpha).toInt()
        icon.draw(canvas)
    }

    private fun drawWaves(canvas: Canvas, left: Float, bodyWidth: Float, alpha: Float) {
        // How far the waves have gone from following the voice to rolling along by themselves.
        val rolling = when {
            mode == BubbleMode.WORKING -> if (previous.isListening) time else 1f
            mode.isListening -> 0f
            else -> if (previous == BubbleMode.WORKING) 1f else 0f
        }
        val clock = System.currentTimeMillis() / 160.0
        val inset = dp(15f)
        val step = (bodyWidth - 2 * inset) / levels.size
        val tallest = pillHeight * 0.55f
        wave.alpha = (255 * alpha).toInt()
        for (i in levels.indices) {
            val roll = (0.14 + 0.14 * sin(clock - i * 0.7)).toFloat()
            val half = (tallest * mix(levels[i] * levels[i], roll, rolling) + dp(1f)) / 2
            val x = left + inset + step * (i + 0.5f)
            canvas.drawLine(x, height / 2f - half, x, height / 2f + half, wave)
        }
    }

    private fun sampleLevel() {
        val now = System.currentTimeMillis()
        if (now - lastSample < 55) return
        lastSample = now
        levels.copyInto(levels, 0, 1)
        levels[levels.lastIndex] = level()
    }

    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private var isHolding = false
    private val hold = Runnable {
        // Also from undo, so several things can be said one after the other.
        val canHold = mode == BubbleMode.IDLE || mode == BubbleMode.UNDO
        if (!canHold || time < 1f) return@Runnable
        listener.onHold()
        isHolding = mode == BubbleMode.HOLDING
        if (isHolding) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun endHold(isShort: Boolean) {
        isHolding = false
        // It may have stopped by itself already, for example when the microphone is taken.
        if (mode != BubbleMode.HOLDING) return
        if (isShort) return listener.onHoldTooShort()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        listener.onHoldEnd()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                isHolding = false
                removeCallbacks(hold)
                postDelayed(hold, HOLD_MS)
            }
            MotionEvent.ACTION_MOVE -> if (!isHolding) {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (dragging || abs(dx) > slop || abs(dy) > slop) {
                    dragging = true
                    removeCallbacks(hold)
                    listener.onDrag(dx, dy)
                    downX = event.rawX
                    downY = event.rawY
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold)
                when {
                    isHolding -> endHold(isShort = event.eventTime - event.downTime < SLOW_TAP_MS)
                    dragging -> listener.onDrop()
                    // The buttons are still moving, so this is a second tap that was meant for the first.
                    time < 1f -> Unit
                    mode == BubbleMode.LISTENING && event.x < margin + buttonSize + gap / 2 -> {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        listener.onCancel()
                    }
                    else -> performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                if (isHolding) endHold(isShort = false) else if (dragging) listener.onDrop()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        when (mode) {
            BubbleMode.IDLE -> listener.onStart()
            BubbleMode.LISTENING -> listener.onDone()
            BubbleMode.UNDO -> listener.onUndo()
            BubbleMode.HOLDING, BubbleMode.WORKING -> Unit
        }
        return true
    }

    private companion object {
        /** How long a press takes to become a hold. */
        const val HOLD_MS = 250L
        /** A press that ends before this was only a slow tap. */
        const val SLOW_TAP_MS = 600L
    }
}
