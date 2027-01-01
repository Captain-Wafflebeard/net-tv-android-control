package com.shizuku.nettvremote.input

/** What to press on the TV to turn the text it has into the text on the phone. */
data class TypingEdit(val backspaces: Int, val insert: String) {
    val isEmpty get() = backspaces == 0 && insert.isEmpty()
}

/**
 * Compares the whole text instead of watching single keys, because phone keyboards also replace
 * words: autocorrect turning "teh" into "the" becomes two Backspaces and "he".
 */
fun typingEdit(onTv: String, wanted: String): TypingEdit {
    var same = onTv.commonPrefixWith(wanted).length
    // Never cut an emoji (two chars) in half.
    if (same > 0 && onTv[same - 1].isHighSurrogate()) same--
    return TypingEdit(onTv.codePointCount(same, onTv.length), wanted.substring(same))
}

/** The box's key input only knows the characters of an English keyboard. */
fun isTypeable(text: String) = text.all { it in ' '..'~' }

/**
 * The part of the text that is ready to be sent while typing. English is sent letter by letter.
 * Other scripts are pasted, so a word the keyboard is still composing ([composing], underlined on
 * screen) waits until it is finished.
 */
fun readyToSend(text: String, composing: IntRange?): String {
    if (composing == null || composing.isEmpty()) return text
    val start = composing.first.coerceIn(0, text.length)
    return if (isTypeable(text.substring(start))) text else text.substring(0, start)
}
