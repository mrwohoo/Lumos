// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

/** Text -> Morse timing. Standard PARIS timing: dot = 1 unit, dash = 3, gaps 1 / 3 / 7. */
object Morse {
    private val CODE = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
        'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
        'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
        'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '\'' to ".----.", '!' to "-.-.--",
        '/' to "-..-.", '(' to "-.--.", ')' to "-.--.-", '&' to ".-...", ':' to "---...",
        ';' to "-.-.-.", '=' to "-...-", '+' to ".-.-.", '-' to "-....-", '_' to "..--.-",
        '"' to ".-..-.", '$' to "...-..-", '@' to ".--.-."
    )

    const val MIN_WPM = 5
    const val MAX_WPM = 20

    fun unitMs(wpm: Int): Long = 1200L / wpm.coerceIn(MIN_WPM, MAX_WPM)

    private fun words(text: String) =
        text.uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** Human-readable dots and dashes: letters separated by a space, words by " / ". */
    fun symbols(text: String): String =
        words(text)
            .map { w -> w.mapNotNull { CODE[it] }.joinToString(" ") }
            .filter { it.isNotEmpty() }
            .joinToString("   /   ")

    /** Alternating durations in ms, starting with ON: [on, off, on, off, ..., on]. */
    fun pattern(text: String, wpm: Int): LongArray {
        val u = unitMs(wpm)
        val out = ArrayList<Long>()
        for (w in words(text)) {
            var wrote = false
            for (ch in w) {
                val code = CODE[ch] ?: continue
                for (s in code) {
                    out.add(if (s == '.') u else 3 * u)
                    out.add(u)                       // gap between symbols
                }
                out[out.size - 1] = 3 * u            // gap between letters
                wrote = true
            }
            if (wrote) out[out.size - 1] = 7 * u     // gap between words
        }
        if (out.isNotEmpty()) out.removeAt(out.size - 1)   // no trailing gap
        return out.toLongArray()
    }
}
