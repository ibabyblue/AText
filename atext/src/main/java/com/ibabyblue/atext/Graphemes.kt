package com.ibabyblue.atext

import java.text.BreakIterator
import java.util.Locale

/** Suppress legacy platform break opportunities inside modern emoji sequences on older Android. */
internal fun graphemeEnds(text: String): IntArray {
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(text)
    val ends = ArrayList<Int>()
    var end = iterator.next()
    var regionalRun = 0
    var position = 0
    while (end != BreakIterator.DONE) {
        while (position < end) {
            val cp = text.codePointAt(position)
            regionalRun = if (cp in 0x1f1e6..0x1f1ff) regionalRun + 1 else 0
            position += Character.charCount(cp)
        }
        if (end == text.length) ends.add(end)
        else {
            val left = text.codePointBefore(end)
            val right = text.codePointAt(end)
            // GB11 joins a pictograph after a ZWJ; an ordinary following letter starts a new
            // cluster.
            val joinsEmoji =
                left == 0x200d &&
                    (right in 0x1f000..0x1faff ||
                        right in 0x2300..0x27ff ||
                        right in 0x2b00..0x2bff)
            if (
                !joinsEmoji &&
                    right != 0x200d &&
                    right !in 0x1f3fb..0x1f3ff &&
                    right !in 0xe0020..0xe007f &&
                    !(right in 0x1f1e6..0x1f1ff && regionalRun % 2 == 1)
            )
                ends.add(end)
        }
        end = iterator.next()
    }
    return ends.toIntArray()
}
