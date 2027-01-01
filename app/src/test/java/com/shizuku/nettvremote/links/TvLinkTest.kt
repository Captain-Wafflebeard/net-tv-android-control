package com.shizuku.nettvremote.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvLinkTest {
    private val id = "dQw4w9WgXcQ"
    private fun smartTube(input: String) = (parseTvLink(input) as TvLink.YouTube).url

    @Test
    fun plainTextIsASearch() {
        assertEquals(TvLink.Search("lo-fi beats"), parseTvLink("  lo-fi beats\n"))
        assertEquals(TvLink.Search("what is node.js"), parseTvLink("what is node.js"))
        assertEquals(TvLink.Search("re: zero"), parseTvLink("re: zero"))
        assertEquals(TvLink.Search("3.5"), parseTvLink("3.5"))
        assertEquals(TvLink.Search("https"), parseTvLink("https"))
        assertEquals(TvLink.Empty, parseTvLink(" \n\t"))
    }

    @Test
    fun searchLinksAreEncoded() {
        val nepali = TvLink.Search("नेपाली गीत")
        assertEquals(
            "https://www.youtube.com/results?search_query=" +
                "%E0%A4%A8%E0%A5%87%E0%A4%AA%E0%A4%BE%E0%A4%B2%E0%A5%80%20%E0%A4%97%E0%A5%80%E0%A4%A4",
            nepali.urlFor(Target.SmartTube),
        )
        assertEquals(
            "https://www.youtube.com/results?search_query=a%26b%3Dc%20%2B%20%25%20%27%22%24%28x%29%23",
            TvLink.Search("a&b=c + % '\"\$(x)#").urlFor(Target.SmartTube),
        )
        assertEquals("https://www.google.com/search?q=hi%20there", TvLink.Search("hi there").urlFor(Target.Firefox))
    }

    @Test
    fun everyKindOfVideoLink() {
        val plain = "https://www.youtube.com/watch?v=$id"
        for (link in listOf(
            "https://www.youtube.com/watch?v=$id",
            "http://youtube.com/watch?feature=share&v=$id",
            "HTTPS://M.YouTube.com/watch?v=$id",
            "m.youtube.com/watch?v=$id",
            "youtu.be/$id",
            "https://youtu.be/$id?si=AbCdEf",
            "https://www.youtube.com/shorts/$id?feature=share",
            "https://youtube.com/live/$id",
            "https://www.youtube.com/embed/$id",
            "https://music.youtube.com/watch?v=$id&si=x",
            "Look at this! https://youtu.be/$id.",
        )) {
            assertEquals(link, plain, smartTube(link))
        }
    }

    @Test
    fun startTimeIsKept() {
        fun start(link: String) = smartTube(link).substringAfter("$id", "")
        assertEquals("&t=90s", start("https://youtu.be/$id?t=90"))
        assertEquals("&t=90s", start("https://youtu.be/$id?si=q&t=90s"))
        assertEquals("&t=90s", start("https://www.youtube.com/watch?v=$id&t=1m30s"))
        assertEquals("&t=3723s", start("https://www.youtube.com/watch?v=$id&t=1h2m3s"))
        assertEquals("&t=42s", start("https://www.youtube.com/embed/$id?start=42"))
        assertEquals("&t=75s", start("https://www.youtube.com/watch?v=$id#t=1m15s"))
        assertEquals("", start("https://youtu.be/$id?t=0"))
        assertEquals("", start("https://youtu.be/$id?t=soon"))
    }

    /** SmartTube would open the playlist instead of the video, and ignore the start time. */
    @Test
    fun aVideoInAPlaylistOpensTheVideo() {
        assertEquals(
            "https://www.youtube.com/watch?v=$id&t=10s",
            smartTube("https://www.youtube.com/watch?v=$id&list=PL123456&index=2&t=10"),
        )
    }

    @Test
    fun playlistsAndChannels() {
        val channel = "UCuAXFkgsw1L7xaCfnd5JJOw"
        assertEquals("https://www.youtube.com/playlist?list=PL12-_ab", smartTube("https://www.youtube.com/playlist?list=PL12-_ab&si=1"))
        assertEquals("https://www.youtube.com/playlist?list=PL12", smartTube("https://music.youtube.com/playlist?list=PL12"))
        assertEquals("https://www.youtube.com/playlist?list=PL12", smartTube("https://music.youtube.com/browse/VLPL12"))
        assertEquals("https://www.youtube.com/channel/$channel", smartTube("https://youtube.com/channel/$channel/videos"))
        assertEquals("https://www.youtube.com/channel/$channel", smartTube("https://music.youtube.com/channel/$channel"))
        assertEquals("https://www.youtube.com/@SomeOne", smartTube("https://www.youtube.com/@SomeOne/streams?si=3"))
        assertEquals("https://www.youtube.com/c/SomeOne", smartTube("https://www.youtube.com/c/SomeOne"))
        assertEquals("https://www.youtube.com/user/SomeOne", smartTube("https://www.youtube.com/user/SomeOne"))
        assertEquals("https://www.youtube.com/", smartTube("youtube.com"))
    }

    @Test
    fun youTubeSearchPagesBecomeSearches() {
        assertEquals(TvLink.Search("cat videos"), parseTvLink("https://www.youtube.com/results?search_query=cat+videos"))
    }

    @Test
    fun otherLinksOpenInFirefox() {
        for (link in listOf(
            "https://example.com/a?b=c&d=e#f",
            "http://192.168.1.1:8080/",
            "https://www.youtube.com/feed/trending",
            "https://notyoutube.com/watch?v=$id",
            "https://youtube.com.evil.example/watch?v=$id",
        )) {
            assertEquals(TvLink.Web(link), parseTvLink(link))
        }
        assertEquals(TvLink.Web("https://example.com.np"), parseTvLink("example.com.np"))
        assertEquals(Target.Firefox, TvLink.Web("https://a.com").bestTarget)
        assertNull(TvLink.Web("https://a.com").urlFor(Target.SmartTube))
    }

    @Test
    fun punctuationAroundALinkIsNotPartOfIt() {
        assertEquals(TvLink.Web("https://a.com/x"), parseTvLink("(see https://a.com/x)."))
        assertEquals(TvLink.Web("https://a.com/Mercury_(planet)"), parseTvLink("https://a.com/Mercury_(planet)"))
    }

    /** "youtube.com@evil.example" goes to evil.example, so it must not count as YouTube. */
    @Test
    fun disguisedLinksAreNotYouTube() {
        assertEquals(TvLink.Web("https://evil.example/watch?v=$id"), parseTvLink("https://www.youtube.com@evil.example/watch?v=$id"))
        assertEquals(TvLink.NotAllowed, parseTvLink("https://evil.example\\@www.youtube.com/watch?v=$id"))
    }

    @Test
    fun onlyHttpAndHttpsLinks() {
        for (link in listOf(
            "intent://scan/#Intent;scheme=zxing;end", "file:///sdcard/x", "javascript:alert(1)",
            "content://com.android/x", "ftp://example.com/", "market://details?id=x", "https://", "https://..",
        )) {
            val result = parseTvLink(link)
            assertTrue("$link -> $result", result is TvLink.NotAllowed || result is TvLink.Search && "://" == link.takeLast(3))
        }
    }

    @Test
    fun unsafeCharactersAreEscaped() {
        assertEquals(
            TvLink.Web("https://example.com/%27;reboot;%27?q=%22%60id%60%22\$(id)"),
            parseTvLink("https://example.com/';reboot;'?q=\"`id`\"\$(id)"),
        )
        assertEquals(TvLink.Web("https://example.com/%E0%A4%A8"), parseTvLink("https://example.com/न"))
        assertEquals(TvLink.Web("https://xn--bcher-kva.example/"), parseTvLink("https://bücher.example/"))
    }
}
