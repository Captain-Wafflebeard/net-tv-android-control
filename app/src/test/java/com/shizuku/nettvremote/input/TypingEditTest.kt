package com.shizuku.nettvremote.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingEditTest {
    @Test
    fun typingAndDeleting() {
        assertEquals(TypingEdit(0, "o"), typingEdit("hell", "hello"))
        assertEquals(TypingEdit(2, ""), typingEdit("hello", "hel"))
        assertEquals(TypingEdit(5, ""), typingEdit("hello", ""))
        assertTrue(typingEdit("same", "same").isEmpty)
    }

    @Test
    fun autocorrectAndSuggestionsReplaceTheWord() {
        assertEquals(TypingEdit(2, "he "), typingEdit("teh", "the "))
        assertEquals(TypingEdit(0, "rrow "), typingEdit("see you tomo", "see you tomorrow "))
    }

    @Test
    fun editingInTheMiddleRetypesTheRest() {
        assertEquals(TypingEdit(3, "X cd"), typingEdit("ab cd", "abX cd"))
    }

    @Test
    fun emojiCountAsOneBackspaceAndAreNotCutInHalf() {
        assertEquals(TypingEdit(1, ""), typingEdit("a😀", "a"))
        assertEquals(TypingEdit(1, "😁"), typingEdit("a😀", "a😁"))
    }

    @Test
    fun otherScriptsWaitForTheWordToBeFinished() {
        assertEquals("hel", readyToSend("hel", 0..2))
        assertEquals("hi ", readyToSend("hi नेपा", 3..6))
        assertEquals("hi नेपाल ", readyToSend("hi नेपाल ", null))
    }

    @Test
    fun typeableCharacters() {
        assertTrue(isTypeable("it's 100% OK ~"))
        assertEquals(false, isTypeable("é"))
        assertEquals(false, isTypeable("line\nbreak"))
    }
}
