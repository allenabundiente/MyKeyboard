package com.mechboard.settings

import android.widget.EditText
import com.mechboard.input.CtrlCommand
import com.mechboard.input.EditorBridge
import com.mechboard.input.trailingWordDeletionCodePoints

/** EditorBridge for the test field and live preview inside the setup screen. */
class EditTextBridge(private val edit: EditText) : EditorBridge {

    private var composingStart: Int = -1
    private var composingLength: Int = 0

    override fun commitText(text: String) {
        val editable = edit.text
        val a = edit.selectionStart
        val b = edit.selectionEnd
        val start = if (a < 0 || b < 0) editable.length else minOf(a, b)
        val end = if (a < 0 || b < 0) editable.length else maxOf(a, b)
        editable.replace(start, end, text)
        edit.setSelection((start + text.length).coerceAtMost(edit.text.length))
        composingStart = -1
        composingLength = 0
    }

    override fun setComposingText(text: String) {
        val editable = edit.text
        val start = if (composingStart in 0..editable.length) {
            composingStart
        } else {
            val a = edit.selectionStart
            val b = edit.selectionEnd
            if (a < 0 || b < 0) editable.length else minOf(a, b)
        }
        val end = (start + composingLength).coerceAtMost(editable.length)
        editable.replace(start, end, text)
        if (text.isEmpty()) {
            composingStart = -1
            composingLength = 0
        } else {
            composingStart = start
            composingLength = text.length
        }
        edit.setSelection((start + text.length).coerceAtMost(edit.text.length))
    }

    override fun finishComposingText() {
        composingStart = -1
        composingLength = 0
    }

    override fun hasSelection(): Boolean {
        val a = edit.selectionStart
        val b = edit.selectionEnd
        return a >= 0 && b >= 0 && a != b
    }

    override fun deleteSelection() = commitText("")

    override fun deleteBackwardCodePoints(codePoints: Int) {
        if (codePoints <= 0) return
        val editable = edit.text
        val a = edit.selectionStart
        val b = edit.selectionEnd
        val cursor = if (a < 0) editable.length else minOf(a, b)
        if (cursor <= 0) return
        val available = Character.codePointCount(editable, 0, cursor)
        val targetChars = cursor - Character.offsetByCodePoints(editable, cursor, -minOf(codePoints, available))
        editable.delete(targetChars, cursor)
        edit.setSelection(targetChars)
    }

    override fun textBeforeCursor(maxChars: Int): CharSequence? {
        val editable = edit.text
        val a = edit.selectionStart
        val b = edit.selectionEnd
        val cursor = if (a < 0) editable.length else minOf(a, b)
        if (cursor <= 0) return null
        val from = (cursor - maxChars).coerceAtLeast(0)
        return editable.subSequence(from, cursor)
    }

    override fun performEditorAction(action: Int) = commitText("\n")

    override fun pasteFromClipboard() {
        edit.onTextContextMenuItem(android.R.id.paste)
    }

    override fun performCtrlCommand(command: CtrlCommand) {
        when (command) {
            CtrlCommand.SELECT_ALL -> edit.onTextContextMenuItem(android.R.id.selectAll)
            CtrlCommand.COPY -> edit.onTextContextMenuItem(android.R.id.copy)
            CtrlCommand.CUT -> edit.onTextContextMenuItem(android.R.id.cut)
            CtrlCommand.PASTE -> edit.onTextContextMenuItem(android.R.id.paste)
            CtrlCommand.UNDO -> edit.onTextContextMenuItem(android.R.id.undo)
            CtrlCommand.REDO -> edit.onTextContextMenuItem(android.R.id.redo)
            CtrlCommand.DELETE_WORD -> {
                if (hasSelection()) {
                    deleteSelection()
                    return
                }
                val before = textBeforeCursor(128)?.toString() ?: return
                val count = trailingWordDeletionCodePoints(before)
                if (count > 0) deleteBackwardCodePoints(count)
            }
        }
    }

    override fun moveCursorBy(direction: Int) {
        val length = edit.text.length
        val a = edit.selectionStart
        val b = edit.selectionEnd
        if (a < 0 || b < 0) return
        val target = (a + direction).coerceIn(0, length)
        edit.setSelection(target)
    }
}
