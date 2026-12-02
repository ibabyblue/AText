package com.ibabyblue.atext.compose

import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextGeometricTransform
import com.ibabyblue.atext.canvas.TextFlow

/**
 * Insert visual row breaks and measured gaps while keeping IME, clipboard and selection offsets in
 * the source document.
 */
internal fun TextFlow.transformation(): VisualTransformation {
    val original = text
    val forward = IntArray(original.length + 1)
    val reverse = ArrayList<Int>()
    reverse.add(0)
    var offset = 0
    val result = buildAnnotatedString {
        fun insert(c: Char) {
            append(c)
            reverse.add(offset)
        }
        fun source() {
            forward[offset] = length
            append(original[offset++])
            reverse.add(offset)
            forward[offset] = length
        }
        var row = 0
        var x = 0f
        for (f in fragments) {
            while (row < f.y / lineHeight) {
                if (offset < f.start && original.getOrNull(offset) == '\n') source()
                else insert('\n')
                row++
                x = 0f
            }
            val left = f.x + f.line.getLineLeft(0)
            val space = left - x
            if (space > 0.25f)
                withStyle(
                    SpanStyle(
                        textGeometricTransform =
                            TextGeometricTransform(
                                scaleX = space / paint.measureText("\u00a0").coerceAtLeast(1f)
                            )
                    )
                ) {
                    insert('\u00a0')
                }
            insert(if (f.line.getParagraphDirection(0) < 0) '\u2067' else '\u2066')
            while (offset < f.end) source()
            insert('\u2069')
            x = f.x + f.line.getLineRight(0)
        }
        while (offset < original.length) source()
        forward[offset] = length
    }
    val mapped =
        TransformedText(
            result,
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = forward[offset]

                override fun transformedToOriginal(offset: Int) = reverse[offset]
            },
        )
    return VisualTransformation {
        if (it.text == original) mapped else TransformedText(it, OffsetMapping.Identity)
    }
}
