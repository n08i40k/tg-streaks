package ru.n08i40k.streaks.util

import java.text.BreakIterator

// спизжено :p
object HiddenPayload {
    private const val MARKER = '\u2063'
    private val ALPHABET = charArrayOf('\u200B', '\u200C', '\u200D', '\u2060')

    fun encodedLength(payload: String): Int =
        payload.toByteArray(Charsets.UTF_8).size * 4 + 2

    fun embed(payload: String, visible: String): String {
        val hidden = buildString(encodedLength(payload)) {
            append(MARKER)

            for (byte in payload.toByteArray(Charsets.UTF_8)) {
                val value = byte.toInt() and 0xFF

                for (shift in 6 downTo 0 step 2)
                    append(ALPHABET[(value shr shift) and 0b11])
            }

            append(MARKER)
        }

        val splitAt = BreakIterator.getCharacterInstance()
            .apply { setText(visible) }
            .let { if (visible.isEmpty()) 0 else it.following(0) }
            .coerceIn(0, visible.length)

        return visible.substring(0, splitAt) + hidden + visible.substring(splitAt)
    }

    fun extract(text: String): String? {
        val start = text.indexOf(MARKER)

        if (start < 0)
            return null

        val end = text.indexOf(MARKER, start + 1)

        if (end < 0 || (end - start - 1) % 4 != 0)
            return null

        val bytes = ByteArray((end - start - 1) / 4)

        for (i in bytes.indices) {
            var value = 0

            for (j in 0 until 4) {
                val digit = ALPHABET.indexOf(text[start + 1 + i * 4 + j])

                if (digit < 0)
                    return null

                value = (value shl 2) or digit
            }

            bytes[i] = value.toByte()
        }

        return bytes.toString(Charsets.UTF_8)
    }
}
