package com.shizuku.nettvremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvAppTest {
    private val smartTube = TvApp("org.smarttube.stable", null, "SmartTube")
    private val official = TvApp("com.google.android.youtube.tv", null, "YouTube")
    private val music = TvApp("com.google.android.youtube.tvmusic", null, "YouTube Music")
    private val fork = TvApp("some.fork", null, "SmartTube")
    private val firefox = TvApp("org.mozilla.firefox", null, "Firefox")

    @Test
    fun smartTubeComesBeforeYouTube() {
        assertEquals(smartTube, listOf(official, music, smartTube).findYouTube())
        assertEquals(official, listOf(music, official).findYouTube())
        assertEquals(fork, listOf(music, fork).findYouTube())
        assertNull(listOf(music).findYouTube())
    }

    @Test
    fun pinsStartWithSmartTubeAndFirefox() {
        val installed = listOf(firefox, music, official, smartTube)
        assertEquals(listOf(smartTube, firefox), installed.pinned(chosen = null))
        assertEquals(listOf(music, smartTube), installed.pinned(listOf("com.google.android.youtube.tvmusic", "gone", "org.smarttube.stable")))
        assertEquals(emptyList<TvApp>(), installed.pinned(emptyList()))
    }
}
