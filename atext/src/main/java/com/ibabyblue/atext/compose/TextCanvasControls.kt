package com.ibabyblue.atext.compose

import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.ibabyblue.atext.canvas.*

@Stable
class TextCanvasControls internal constructor() {
    internal var editor by mutableStateOf<CanvasEditor?>(null)
    val canUndo
        get() = editor?.canUndo == true

    val canRedo
        get() = editor?.canRedo == true

    fun undo() {
        editor?.undo()
    }

    fun redo() {
        editor?.redo()
    }

    fun finishEditing() {
        editor?.finish?.invoke()
    }

    fun reloadImages() {
        editor?.let { it.imageGeneration++ }
    }

    fun insertImage(image: CanvasImage): Boolean = editor?.insert(image) == true

    fun removeImage(id: String) {
        editor?.let {
            it.commit(
                it.document.copy(images = it.document.images.filterNot { image -> image.id == id })
            )
        }
    }

    fun rotateImage(id: String, degrees: Float) {
        editor?.rotate?.invoke(id, degrees)
    }
}

@Composable fun rememberTextCanvasControls() = remember { TextCanvasControls() }

internal class CanvasEditor(initial: CanvasDocument) {
    private val history = DocumentHistory()
    var document by mutableStateOf(initial)
        private set

    var field by mutableStateOf(TextFieldValue(initial.text))
        private set

    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var editable = true
    var imageGeneration by mutableIntStateOf(0)
    var finish: () -> Unit = {}
    var rotate: (String, Float) -> Unit = { _, _ -> }
    var publish: (CanvasDocument) -> Unit = {}
    private var pending: CanvasDocument? = null

    private fun refresh() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun external(next: CanvasDocument) {
        if (next == document) {
            pending = null
            return
        }
        if (field.composition != null) {
            pending = next
            return
        }
        history.clear()
        apply(next)
    }

    private fun apply(next: CanvasDocument) {
        document = next
        if (field.text != next.text || field.composition != null)
            field =
                TextFieldValue(
                    next.text,
                    TextRange(field.selection.end.coerceAtMost(next.text.length)),
                )
        refresh()
    }

    fun commit(next: CanvasDocument) {
        if (!editable || field.composition != null || next == document) return
        history.record(document)
        apply(next)
        publish(next)
    }

    fun input(next: TextFieldValue) {
        if (!editable && next.text != field.text) return
        field = next
        if (next.composition != null) return
        pending?.let {
            pending = null
            external(it)
            return
        }
        val before = document.text
        if (before == next.text) return
        val start = before.commonPrefixWith(next.text).length
        var end = before.length
        var newEnd = next.text.length
        while (end > start && newEnd > start && before[end - 1] == next.text[newEnd - 1]) {
            end--
            newEnd--
        }
        commit(
            CanvasDocument(
                next.text,
                document.images.map { it.afterEdit(start, end - start, newEnd - start) },
            )
        )
    }

    fun insert(image: CanvasImage): Boolean {
        if (!editable || field.composition != null || document.images.any { it.id == image.id })
            return false
        commit(document.copy(images = document.images + image))
        return true
    }

    fun undo() {
        if (editable && field.composition == null)
            history.undo(document)?.let {
                apply(it)
                publish(it)
            }
    }

    fun redo() {
        if (editable && field.composition == null)
            history.redo(document)?.let {
                apply(it)
                publish(it)
            }
    }
}
