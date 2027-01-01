package com.shizuku.nettvremote

import com.shizuku.nettvremote.adb.AdbConnection
import com.shizuku.nettvremote.adb.AdbStream
import java.io.BufferedReader
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** The box understood the request but could not do it. The connection itself is fine. */
class TvBoxException(message: String) : IOException(message)

/** Everything the remote can do on a connected box. All calls block. */
@OptIn(ExperimentalEncodingApi::class)
class TvBox(private val connection: AdbConnection, helperJar: ByteArray) : Closeable {
    private val helper: Helper? = try {
        connection.push(helperJar.inputStream(), HELPER_PATH)
        Helper(connection.open("exec:CLASSPATH=$HELPER_PATH app_process / $HELPER_CLASS 2>/dev/null"))
    } catch (e: IOException) {
        // Unusual firmware: the slower standard Android commands below still work.
        if (!connection.isOpen) throw e
        null
    }

    /** False when falling back to Android's slower "input" command. */
    val isFast get() = helper != null

    fun ping() {
        if (helper != null) helper.request("ping") else connection.shell("echo")
    }

    fun press(key: TvKey) {
        if (helper != null) {
            helper.request("key ${key.code}")
        } else {
            connection.shell("input keyevent ${key.code}")
        }
    }

    fun type(text: String) {
        if (helper != null) {
            helper.request("text ${Base64.encode(text.toByteArray())}")
        } else {
            if (text.any { it !in ' '..'~' }) throw TvBoxException("unsupported characters")
            connection.shell("input text ${shellQuote(text.replace(" ", "%s"))}")
        }
    }

    fun apps(): List<TvApp> {
        val apps = helper?.request("apps")?.mapNotNull(::parseApp)
            // Added apps, plus the ones with a button of their own, which may be preinstalled.
            ?: connection.shell("pm list packages -3; pm list packages | grep -E 'youtube|smarttube|nettv'").lines()
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:").trim() }
                .distinct()
                .map { TvApp(it, activity = null, label = it) }
        return apps.sortedBy { it.label.lowercase() }
    }

    /** The app's icon as a PNG, or null if the box can't provide it. */
    fun icon(app: TvApp): ByteArray? = helper?.request("icon ${app.packageName}")
        ?.firstOrNull { it.startsWith("icon ") }
        ?.let { Base64.decode(it.removePrefix("icon ")) }

    fun launch(app: TvApp) {
        val command = if (app.activity != null) {
            "am start -a android.intent.action.MAIN -n ${shellQuote("${app.packageName}/${app.activity}")}"
        } else {
            "monkey -p ${shellQuote(app.packageName)} 1"
        }
        startActivity(command)
    }

    fun openSettings() = startActivity("am start -a android.settings.SETTINGS")

    /** Copies an APK to the box and installs it, or updates it if it is already there. */
    fun install(apk: InputStream, onProgress: (Long) -> Unit) {
        try {
            connection.push(apk, INSTALL_PATH, onProgress)
            val printed = connection.shell("pm install -r $INSTALL_PATH", INSTALL_TIMEOUT_MS)
            if (printed.lines().none { it.trim() == "Success" }) {
                throw TvBoxException(installProblem(printed))
            }
        } finally {
            runCatching { connection.shell("rm -f $INSTALL_PATH") }
        }
    }

    private fun startActivity(command: String) {
        val printed = connection.shell(command)
        if ("Error" in printed || "No activities found" in printed) {
            throw TvBoxException(printed.lines().firstOrNull { "Error" in it } ?: "could not open")
        }
    }

    override fun close() = connection.close()

    /** Talks to the small program from :helper that stays running on the box. */
    private class Helper(private val stream: AdbStream) {
        private val reader: BufferedReader = stream.input.bufferedReader()

        init {
            val greeting = reader.readLine()
            if (greeting != "ready") {
                stream.close()
                throw IOException("Helper did not start: $greeting")
            }
            stream.readTimeoutMs = ANSWER_TIMEOUT_MS
        }

        @Synchronized
        fun request(line: String): List<String> {
            stream.output.write("$line\n".toByteArray())
            val answer = mutableListOf<String>()
            while (true) {
                val next = reader.readLine() ?: throw IOException("The connection was lost.")
                when {
                    next == "ok" -> return answer
                    next.startsWith("err ") -> throw TvBoxException(next.removePrefix("err "))
                    else -> answer += next
                }
            }
        }
    }

    companion object {
        private const val HELPER_PATH = "/data/local/tmp/nettv-remote-helper.jar"
        private const val HELPER_CLASS = "com.shizuku.nettvremote.helper.Main"
        private const val ANSWER_TIMEOUT_MS = 8_000L
        private const val INSTALL_PATH = "/data/local/tmp/nettv-remote-install.apk"
        private const val INSTALL_TIMEOUT_MS = 5 * 60_000L

        /** Turns "Failure [INSTALL_FAILED_...]" into something useful. */
        internal fun installProblem(printed: String): String = when {
            "INSUFFICIENT_STORAGE" in printed -> "The box doesn't have enough free space."
            "OLDER_SDK" in printed -> "This app needs a newer Android version than the box has."
            "NO_MATCHING_ABIS" in printed ->
                "This APK is for another type of processor. Look for an “armeabi-v7a” or “universal” one."
            "UPDATE_INCOMPATIBLE" in printed || "VERSION_DOWNGRADE" in printed ->
                "A different version is already on the box. Uninstall that one first."
            "MISSING_SPLIT" in printed || "PARSE_FAILED" in printed || "INVALID_APK" in printed ->
                "This file isn't a complete APK."
            else -> "The box refused it: ${printed.trim().take(120).ifEmpty { "no reason given" }}"
        }

        internal fun shellQuote(text: String) = "'" + text.replace("'", "'\\''") + "'"

        /** Parses "app PACKAGE/ACTIVITY BASE64(LABEL)". */
        internal fun parseApp(line: String): TvApp? {
            val parts = line.split(' ')
            if (parts.size != 3 || parts[0] != "app" || '/' !in parts[1]) return null
            val label = runCatching { Base64.decode(parts[2]).decodeToString() }.getOrNull()
            val packageName = parts[1].substringBefore('/')
            return TvApp(
                packageName = packageName,
                activity = parts[1].substringAfter('/'),
                label = label?.trim().orEmpty().ifEmpty { packageName },
            )
        }
    }
}
