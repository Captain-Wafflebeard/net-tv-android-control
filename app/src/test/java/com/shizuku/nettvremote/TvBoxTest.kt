package com.shizuku.nettvremote

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TvBoxTest {
    private fun line(component: String, label: String) =
        "$component ${Base64.getEncoder().encodeToString(label.toByteArray())}"

    @Test
    fun parsesAppLines() {
        assertEquals(
            TvApp("com.a", "com.a.Main\$Tv", "नेट TV"),
            TvBox.parseApp(line("com.a/com.a.Main\$Tv", "नेट TV")),
        )
        assertEquals("com.a", TvBox.parseApp(line("com.a/.Main", " "))?.label)
        assertNull(TvBox.parseApp("WARNING: linker: something"))
        assertNull(TvBox.parseApp(""))
    }

    @Test
    fun quotesForTheShell() {
        assertEquals("'a\$b c'", TvBox.shellQuote("a\$b c"))
        assertEquals("'it'\\''s'", TvBox.shellQuote("it's"))
    }

    /** Whatever is in the text, the shell must see it as one plain word. */
    @Test
    fun quotingSurvivesARealShell() {
        for (text in listOf("it's", "'; reboot; '", "\$(id) `id` \$HOME", "a\\b\"c", "-n", "नेपाल 😀", "*", "a\nb")) {
            val shell = ProcessBuilder("sh").start()
            shell.outputStream.use { it.write("printf %s ${TvBox.shellQuote(text)}".toByteArray()) }
            assertEquals(text, shell.inputStream.readBytes().decodeToString())
        }
    }

    @Test
    fun linksAreQuotedAndCheckedAgain() {
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://a.com/?x=1&y=\$(id)' -p 'org.mozilla.firefox'",
            TvBox.viewCommand("https://a.com/?x=1&y=\$(id)", "org.mozilla.firefox"),
        )
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://www.youtube.com/watch?v=x' " +
                "-n 'org.smarttube.stable/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity'",
            TvBox.viewCommand("https://www.youtube.com/watch?v=x", "org.smarttube.stable"),
        )
        assertThrows(IllegalArgumentException::class.java) { TvBox.viewCommand("file:///data/x", "a.b") }
    }

    @Test
    fun digitKeysMatchTheirNumbers() {
        assertEquals(TvKey.Digit0, TvKey.digit(0))
        assertEquals(TvKey.Digit9, TvKey.digit(9))
    }
}
