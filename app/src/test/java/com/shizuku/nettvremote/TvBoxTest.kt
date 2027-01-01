package com.shizuku.nettvremote

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvBoxTest {
    private fun line(component: String, label: String) =
        "app $component ${Base64.getEncoder().encodeToString(label.toByteArray())}"

    @Test
    fun parsesAppLines() {
        assertEquals(
            TvApp("com.a", "com.a.Main\$Tv", "नेट TV"),
            TvBox.parseApp(line("com.a/com.a.Main\$Tv", "नेट TV")),
        )
        assertEquals("com.a", TvBox.parseApp(line("com.a/.Main", " "))?.label)
        assertNull(TvBox.parseApp("WARNING: linker something"))
        assertNull(TvBox.parseApp(""))
    }

    @Test
    fun quotesForTheShell() {
        assertEquals("'a\$b c'", TvBox.shellQuote("a\$b c"))
        assertEquals("'it'\\''s'", TvBox.shellQuote("it's"))
    }

    @Test
    fun picksTheRightYouTubeApp() {
        val music = TvApp("com.google.android.youtube.tvmusic", null, "YouTube Music")
        val other = TvApp("some.fork", null, "SmartTube")
        val official = TvApp("com.google.android.youtube.tv", null, "YouTube")
        assertEquals(official, listOf(music, other, official).findYouTube())
        assertEquals(other, listOf(music, other).findYouTube())
        assertNull(listOf(music).findYouTube())
    }

    @Test
    fun digitKeysMatchTheirNumbers() {
        assertEquals(TvKey.Digit0, TvKey.digit(0))
        assertEquals(TvKey.Digit9, TvKey.digit(9))
    }
}
