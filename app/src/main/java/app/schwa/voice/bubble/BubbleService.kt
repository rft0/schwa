package app.schwa.voice.bubble

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import androidx.annotation.StringRes
import app.schwa.voice.AppLanguage
import app.schwa.voice.R
import app.schwa.voice.data.ThemeChoice
import app.schwa.voice.dictation.DictationResult
import app.schwa.voice.dictation.DictationState
import app.schwa.voice.graph
import app.schwa.voice.ui.canRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows the floating microphone next to text boxes and types what was said. */
class BubbleService : AccessibilityService(), BubbleView.Listener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val target = TextTarget(this)
    private lateinit var windowManager: WindowManager
    private lateinit var view: BubbleView
    private lateinit var params: WindowManager.LayoutParams

    private var isShown = false
    private var checkJob: Job? = null
    private var settledJob: Job? = null
    private var lastCheck = 0L
    private var undoJob: Job? = null
    private var lastTyped: String? = null

    /** True while the bubble is the one recording, rather than the app's own screen. */
    private var isMine = false

    /** True after a cancel, until the microphone has closed. The bubble stays where it is meanwhile. */
    private var isCancelling = false

    /** How far the user moved the bubble up or down from its usual place. */
    private var shiftY = 0

    private val density get() = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).toInt()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onServiceConnected() {
        windowManager = getSystemService(WindowManager::class.java)
        view = BubbleView(this, { graph.dictation.level.value }, this)
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            // Otherwise Android slides the bubble across the screen each time it changes width.
            if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        }
        view.isDark = isDark()
        _isRunning.value = true

        scope.launch {
            graph.settings.settings.map { Triple(it.bubbleEnabled, it.modelId, it.theme) }.distinctUntilChanged()
                .collect {
                    view.isDark = isDark()
                    checkSoon()
                }
        }
        scope.launch {
            graph.dictation.state.collect { state ->
                if (isMine && state is DictationState.Finishing) setMode(BubbleMode.WORKING)
                if (state == DictationState.Idle) {
                    isCancelling = false
                    checkSoon()
                }
            }
        }
    }

    private fun isDark() = when (graph.settings.value.theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        ThemeChoice.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::view.isInitialized) view.isDark = isDark()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = checkSoon()

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        _isRunning.value = false
        if (isMine) graph.dictation.cancel()
        hide()
        scope.cancel()
        return super.onUnbind(intent)
    }

    /**
     * Looks at the screen right away, so the bubble comes up with the keyboard. Events come in
     * bursts, so there is a short pause between looks and a last one when things have calmed down.
     */
    private fun checkSoon() {
        if (checkJob?.isActive != true) {
            checkJob = scope.launch {
                delay(lastCheck + 50 - SystemClock.uptimeMillis())
                check(isSettled = false)
            }
        }
        settledJob?.cancel()
        settledJob = scope.launch {
            delay(150)
            check(isSettled = true)
        }
    }

    private fun check(isSettled: Boolean) {
        lastCheck = SystemClock.uptimeMillis()
        // While working, stay put: the words still have to go somewhere.
        if (isMine) return
        val dictation = graph.dictation
        val wanted = graph.settings.value.bubbleEnabled && (!dictation.isBusy || isCancelling) &&
            dictation.activeModel != null && canRecord()
        val keyboard = if (wanted) windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } else null
        if (keyboard == null) return hide()

        val node = target.focusedNode()
        if (!target.canType(node)) {
            // Moving from one text box to the next looks like this for a moment.
            if (isSettled) hide()
            return
        }

        val keyboardBounds = Rect().also(keyboard::getBoundsInScreen)
        val fieldBounds = Rect().also { node?.getBoundsInScreen(it) }
        show(keyboardBounds, fieldBounds)
    }

    private fun show(keyboard: Rect, field: Rect) {
        view.isDark = isDark()
        val screen = windowManager.currentBounds()
        // Sit above the box when it rests on the keyboard, so its send button stays free.
        val isDocked = field.height() in 1..dp(200) && field.bottom <= keyboard.top + dp(8) &&
            field.bottom > keyboard.top - dp(96)
        val floor = if (isDocked) field.top else keyboard.top
        params.y = (floor - view.fullHeight - dp(12) + shiftY).coerceIn(dp(40), screen.bottom - view.fullHeight - dp(24))
        place()
        if (!isShown) {
            isShown = true
            if (view.mode != BubbleMode.UNDO) view.mode = BubbleMode.IDLE
            windowManager.addView(view, params)
        }
    }

    private fun hide() {
        if (!isShown) return
        isShown = false
        endUndo()
        windowManager.removeView(view)
    }

    private fun setMode(mode: BubbleMode) {
        view.mode = mode
        place()
    }

    /** Lines the bubble up with its edge of the screen, whatever its current width. */
    private fun place() {
        view.isOnLeft = graph.settings.value.bubbleOnLeft
        params.x = if (view.isOnLeft) dp(12) else windowManager.currentBounds().right - view.fullWidth - dp(12)
        update()
    }

    private fun update() {
        if (isShown) windowManager.updateViewLayout(view, params)
    }

    override fun onStart() = listen(BubbleMode.LISTENING)

    override fun onHold() = listen(BubbleMode.HOLDING)

    override fun onHoldTooShort() = setMode(BubbleMode.LISTENING)

    override fun onHoldEnd() {
        setMode(BubbleMode.WORKING)
        scope.launch {
            // People let go while they are still saying the last word.
            delay(250)
            graph.dictation.stop()
        }
    }

    private fun listen(mode: BubbleMode) {
        if (graph.dictation.isBusy) return
        undoJob?.cancel()
        lastTyped = null
        isCancelling = false
        isMine = true
        setMode(mode)
        graph.dictation.start(::onResult)
    }

    override fun onDone() = graph.dictation.stop()

    override fun onCancel() {
        isCancelling = true
        graph.dictation.cancel()
        isMine = false
        setMode(BubbleMode.IDLE)
        checkSoon()
    }

    private fun onResult(result: DictationResult) {
        scope.launch {
            var typed: String? = null
            when (result) {
                is DictationResult.Done -> {
                    val text = result.transcript.text
                    val spaced = graph.settings.value.language !in UNSPACED
                    typed = withContext(Dispatchers.Default) { target.insert(text, spaced) }
                    if (typed == null) {
                        getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
                        toast(R.string.copied_paste)
                    }
                }
                DictationResult.NothingHeard -> toast(R.string.nothing_heard)
                is DictationResult.Failed -> toast(result.message)
            }
            isMine = false
            if (typed != null) offerUndo(typed) else setMode(BubbleMode.IDLE)
            checkSoon()
        }
    }

    private fun offerUndo(typed: String) {
        lastTyped = typed
        setMode(BubbleMode.UNDO)
        undoJob = scope.launch {
            delay(4000)
            endUndo()
        }
    }

    private fun endUndo() {
        undoJob?.cancel()
        lastTyped = null
        if (view.mode == BubbleMode.UNDO) setMode(BubbleMode.IDLE)
    }

    override fun onUndo() {
        val typed = lastTyped ?: return
        endUndo()
        scope.launch(Dispatchers.Default) { target.undo(typed) }
    }

    override fun onDrag(dx: Float, dy: Float) {
        params.x += dx.toInt()
        params.y += dy.toInt()
        shiftY += dy.toInt()
        update()
    }

    override fun onDrop() {
        val middle = params.x + view.width / 2
        graph.settings.update { it.copy(bubbleOnLeft = middle < windowManager.currentBounds().centerX()) }
        place()
    }

    override fun onWidthChange() = place()

    private fun toast(@StringRes message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun WindowManager.currentBounds(): Rect =
        if (Build.VERSION.SDK_INT >= 30) currentWindowMetrics.bounds
        else resources.displayMetrics.let { Rect(0, 0, it.widthPixels, it.heightPixels) }

    companion object {
        /** Languages written without spaces between sentences. */
        private val UNSPACED = setOf("zh", "ja", "th", "lo", "km", "my", "bo")

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning
    }
}
