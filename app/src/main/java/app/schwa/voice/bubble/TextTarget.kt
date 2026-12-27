package app.schwa.voice.bubble

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE
import androidx.annotation.RequiresApi

/** Types into whichever text box has the cursor, in any app. */
class TextTarget(private val service: AccessibilityService) {

    private val hasEditorApi = Build.VERSION.SDK_INT >= 33

    fun focusedNode(): AccessibilityNodeInfo? = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    /** False for password boxes, which are always left alone. */
    fun canType(node: AccessibilityNodeInfo?): Boolean {
        if (node?.isPassword == true) return false
        if (hasEditorApi) editorAcceptsText()?.let { return it }
        return node?.isEditable == true
    }

    /** Inserts at the cursor. Returns exactly what was typed, or null if there was nowhere to type. */
    fun insert(text: String, spaced: Boolean): String? {
        val node = focusedNode()
        if (!canType(node)) return null
        if (hasEditorApi) insertWithEditor(text, spaced)?.let { return it }
        return node?.let { insertWithNode(it, text, spaced) }
    }

    /** Takes back [typed], but only if it is still right before the cursor. */
    fun undo(typed: String) {
        if (hasEditorApi && undoWithEditor(typed)) return
        val node = focusedNode() ?: return
        val current = node.text?.toString() ?: return
        val end = node.textSelectionEnd
        if (end !in typed.length..current.length) return
        val start = end - typed.length
        if (current.substring(start, end) == typed) setText(node, current.removeRange(start, end), start)
    }

    // Android 13 and later: the same route a keyboard uses, so it works nearly everywhere.

    @RequiresApi(33)
    private fun editorAcceptsText(): Boolean? {
        val method = service.inputMethod ?: return null
        if (!method.currentInputStarted || method.currentInputConnection == null) return null
        val type = method.currentInputEditorInfo?.inputType ?: return null
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_NULL -> null
            InputType.TYPE_CLASS_TEXT -> variation != InputType.TYPE_TEXT_VARIATION_PASSWORD &&
                variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD &&
                variation != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            // Number, phone and date boxes: spoken sentences don't belong there.
            else -> false
        }
    }

    @RequiresApi(33)
    private fun insertWithEditor(text: String, spaced: Boolean): String? {
        val connection = service.inputMethod?.currentInputConnection ?: return null
        val nearby = connection.getSurroundingText(1, 0, 0)
        val before = nearby?.text?.take(nearby.selectionStart.coerceAtLeast(0))?.lastOrNull()
        val typed = withSpace(before, text, spaced)
        connection.commitText(typed, 1, null)
        return typed
    }

    @RequiresApi(33)
    private fun undoWithEditor(typed: String): Boolean {
        val connection = service.inputMethod?.currentInputConnection ?: return false
        val nearby = connection.getSurroundingText(typed.length, 0, 0) ?: return false
        val before = nearby.text.take(nearby.selectionStart.coerceAtLeast(0)).toString()
        if (before == typed) connection.deleteSurroundingText(typed.length, 0)
        return true
    }

    // Older versions: rewrite the text of the box with the new words in place.

    private fun insertWithNode(node: AccessibilityNodeInfo, text: String, spaced: Boolean): String? {
        val current = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val start = node.textSelectionStart.takeIf { it in 0..current.length } ?: current.length
        val end = node.textSelectionEnd.takeIf { it in start..current.length } ?: start
        val typed = withSpace(current.getOrNull(start - 1), text, spaced)
        val done = setText(node, current.replaceRange(start, end, typed), start + typed.length)
        return typed.takeIf { done }
    }

    private fun setText(node: AccessibilityNodeInfo, text: String, cursor: Int): Boolean {
        val ok = node.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) },
        )
        if (ok) {
            node.performAction(
                AccessibilityNodeInfo.ACTION_SET_SELECTION,
                Bundle().apply {
                    putInt(ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                    putInt(ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                },
            )
        }
        return ok
    }

    private fun withSpace(before: Char?, text: String, spaced: Boolean) =
        if (spaced && before != null && !before.isWhitespace() && before !in "([{\"'“‘¿¡" && !text.startsWith("\n")) " $text"
        else text
}
