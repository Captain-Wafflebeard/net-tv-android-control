package com.shizuku.nettvremote.links

import java.net.IDN
import java.net.URLDecoder
import java.net.URLEncoder

/** Where something can be opened on the TV. */
enum class Target { SmartTube, Firefox }

/** What the text in the search box, or a shared text, turned out to be. */
sealed interface TvLink {
    data object Empty : TvLink

    /** Looks like a link, but not one this app may open. */
    data object NotAllowed : TvLink

    data class Search(val query: String) : TvLink

    /** [url] is rewritten to a form SmartTube understands; [original] is what the user gave. */
    data class YouTube(val kind: Kind, val url: String, val original: String) : TvLink {
        enum class Kind { Video, Playlist, Channel, Home }
    }

    data class Web(val url: String) : TvLink
}

/** The app that fits best. */
val TvLink.bestTarget: Target
    get() = if (this is TvLink.Web) Target.Firefox else Target.SmartTube

/** The address to open in [target], or null if that app can't open this. */
fun TvLink.urlFor(target: Target): String? = when (this) {
    TvLink.Empty, TvLink.NotAllowed -> null
    is TvLink.Search -> when (target) {
        Target.SmartTube -> "https://www.youtube.com/results?search_query=${encode(query)}"
        Target.Firefox -> "https://www.google.com/search?q=${encode(query)}"
    }
    is TvLink.YouTube -> if (target == Target.SmartTube) url else original
    is TvLink.Web -> if (target == Target.Firefox) url else null
}

/** Works out what [input] is. Only http and https links are ever returned. */
fun parseTvLink(input: String): TvLink {
    val text = input.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()
    if (text.isEmpty()) return TvLink.Empty

    // Shared texts often have words around the link: "Watch this: https://youtu.be/…".
    val link = HTTP_LINK.find(text)?.value?.let(::withoutPunctuation)
        ?: text.takeIf { BARE_LINK.matches(it) }?.let { "https://$it" }
    if (link == null) {
        return if (OTHER_SCHEME.containsMatchIn(text)) TvLink.NotAllowed else TvLink.Search(text)
    }
    val parts = UrlParts.parse(link) ?: return TvLink.NotAllowed
    return parts.toYouTube() ?: TvLink.Web(parts.toString())
}

/** Drops the full stop or bracket of the sentence around a link, but keeps ".../Mercury_(planet)". */
private fun withoutPunctuation(link: String): String {
    var end = link.length
    while (end > 0) {
        val last = link[end - 1]
        val unopened = last == ')' && link.take(end).count { it == ')' } > link.take(end).count { it == '(' }
        if (last !in ".,;!]>\"'" && !unopened) break
        end--
    }
    return link.take(end)
}

private val HTTP_LINK = Regex("""(?i)\bhttps?://\S+""")
private val OTHER_SCHEME = Regex("""(?i)^(\s*[a-z][a-z0-9+.-]*://|(javascript|data|file|content|intent|about|view-source):\S)""")

/** "example.com", "m.youtube.com/watch?v=…": a link typed without https://. */
private val BARE_LINK = Regex(
    """(?i)([a-z0-9-]+\.)+([a-z]{2,}/\S*|com|org|net|np|in|io|tv|co|edu|gov|uk|info|app|dev|me)(:\d+)?([/?#]\S*)?""",
)

private class UrlParts(
    val scheme: String,
    val host: String,
    val port: String,
    val path: String,
    val query: String,
    val fragment: String,
) {
    val segments = path.split('/').filter { it.isNotEmpty() }

    fun parameter(name: String): String? = parameterIn(query, name)

    fun parameterIn(source: String, name: String): String? = source.split('&')
        .firstOrNull { it.substringBefore('=') == name && '=' in it }
        ?.substringAfter('=')
        ?.let { value -> runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull() }
        ?.takeIf { it.isNotBlank() }

    override fun toString() = buildString {
        append(scheme).append("://").append(host).append(port).append(path)
        if (query.isNotEmpty()) append('?').append(query)
        if (fragment.isNotEmpty()) append('#').append(fragment)
    }

    companion object {
        private val URL = Regex("""(?i)^(https?)://([^/?#\\]+)((?:/[^?#]*)?)(?:\?([^#]*))?(?:#(.*))?$""")
        private val HOST = Regex("""[a-z0-9]([a-z0-9.-]*[a-z0-9])?""")
        private val IPV6 = Regex("""\[[0-9a-f:.]+]""")

        fun parse(link: String): UrlParts? {
            val (scheme, authority, path, query, fragment) = URL.find(link)?.destructured ?: return null
            // Drop "name:password@": it is only ever used to disguise where a link goes.
            val place = authority.substringAfterLast('@')
            val port = Regex(""":\d{1,5}$""").find(place)?.value.orEmpty()
            val name = place.removeSuffix(port).lowercase()
            val host = if (IPV6.matches(name)) {
                name
            } else {
                runCatching { IDN.toASCII(name, IDN.ALLOW_UNASSIGNED) }.getOrNull()
                    ?.takeIf { HOST.matches(it) && ".." !in it } ?: return null
            }
            return UrlParts(
                scheme.lowercase(), host, port, escape(path), escape(query), escape(fragment),
            )
        }

        /** Percent-encodes what may not appear in a URL, leaving existing %XX alone. */
        private fun escape(text: String) = buildString {
            for (byte in text.toByteArray()) {
                val char = (byte.toInt() and 0xff).toChar()
                if (char in '!'..'~' && char !in "\"<>\\^`{|}'") append(char) else append("%%%02X".format(char.code))
            }
        }
    }
}

// ---- YouTube ----

private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")
private val LIST_ID = Regex("""[A-Za-z0-9_-]{2,}""")
private val CHANNEL_ID = Regex("""UC[A-Za-z0-9_-]{22}""")
private val VIDEO_FOLDERS = setOf("shorts", "live", "embed", "v", "e", "video")
private val YOUTUBE_HOSTS = setOf(
    "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
    "youtube-nocookie.com", "www.youtube-nocookie.com",
)

/**
 * Rewrites a YouTube link to the plainest form SmartTube accepts, or returns null if it isn't a
 * YouTube link or is a page SmartTube has no screen for. Everything else is left out on purpose:
 * SmartTube looks for a search word first, then a channel, a playlist and only then a video, so
 * "watch?v=…&list=…" would open the playlist and lose the start time.
 */
private fun UrlParts.toYouTube(): TvLink? {
    val first = segments.firstOrNull().orEmpty()
    fun video(id: String?): TvLink? = id?.takeIf { VIDEO_ID.matches(it) }?.let {
        val start = startSeconds()?.let { seconds -> "&t=${seconds}s" }.orEmpty()
        youTube(TvLink.YouTube.Kind.Video, "watch?v=$it$start")
    }
    fun playlist(id: String?): TvLink? = id?.takeIf { LIST_ID.matches(it) }
        ?.let { youTube(TvLink.YouTube.Kind.Playlist, "playlist?list=$it") }

    if (host == "youtu.be" || host == "www.youtu.be") return video(first)
    if (host !in YOUTUBE_HOSTS) return null
    return when {
        segments.isEmpty() -> youTube(TvLink.YouTube.Kind.Home, "")
        first == "watch" -> video(parameter("v")) ?: playlist(parameter("list"))
        first in VIDEO_FOLDERS -> video(segments.getOrNull(1)) ?: playlist(parameter("list"))
        first == "playlist" -> playlist(parameter("list"))
        first == "results" -> parameter("search_query")?.let { TvLink.Search(it) }
        host == "music.youtube.com" && first == "search" -> parameter("q")?.let { TvLink.Search(it) }
        // YouTube Music's own name for a playlist: "VL" + its id.
        first == "browse" -> segments.getOrNull(1)?.let { id ->
            if (id.startsWith("VL")) playlist(id.drop(2)) else channel(id)
        }
        first == "channel" -> segments.getOrNull(1)?.let(::channel)
        first.startsWith("@") || first.startsWith("%40") ->
            youTube(TvLink.YouTube.Kind.Channel, "@" + first.removePrefix("@").removePrefix("%40"))
        first == "c" || first == "user" ->
            segments.getOrNull(1)?.let { youTube(TvLink.YouTube.Kind.Channel, "$first/$it") }
        else -> null
    }
}

private fun UrlParts.channel(id: String): TvLink? = id.takeIf { CHANNEL_ID.matches(it) }
    ?.let { youTube(TvLink.YouTube.Kind.Channel, "channel/$it") }

private fun UrlParts.youTube(kind: TvLink.YouTube.Kind, page: String) =
    TvLink.YouTube(kind, "https://www.youtube.com/$page", toString())

private fun UrlParts.startSeconds(): Long? {
    val value = parameter("t") ?: parameter("start") ?: parameter("time_continue")
        ?: parameterIn(fragment, "t") ?: return null
    val (hours, minutes, seconds) =
        Regex("""(?i)(?:(\d{1,3})h)?(?:(\d{1,4})m)?(?:(\d{1,6})s?)?""").matchEntire(value)?.destructured
            ?: return null
    fun number(text: String) = text.toLongOrNull() ?: 0
    return (number(hours) * 3600 + number(minutes) * 60 + number(seconds)).takeIf { it > 0 }
}

/** "%20" for spaces rather than "+", which not every reader turns back into a space. */
private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
