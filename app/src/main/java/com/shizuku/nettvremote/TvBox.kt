package com.shizuku.nettvremote

import com.shizuku.nettvremote.adb.AdbConnection
import com.shizuku.nettvremote.input.InputQueue
import com.shizuku.nettvremote.input.TypingEdit
import com.shizuku.nettvremote.input.isTypeable
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** The box understood the request but could not do it. The connection itself is fine. */
open class TvBoxException(message: String) : IOException(message)

/** The box can't receive these characters, neither as keys nor by pasting. */
class CannotTypeException : TvBoxException("unsupported characters")

/** How the pointer on the TV is moved, best first. [id] is what the helper calls it. */
enum class MouseMethod(val id: String) {
    /** A virtual USB mouse. Android 7.1 normally only lets root make one. */
    Virtual("uhid"),

    /** An input device of the box itself that can also move a pointer. */
    BuiltIn("evdev"),

    /** Mouse events handed to the app on screen, with a pointer drawn by the helper. */
    Drawn("drawn"),

    /** The same without a pointer, where the helper isn't allowed to draw one. */
    Invisible("invisible");

    val hasPointer get() = this != Invisible
}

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
        if (helper != null) helper.request("ping", PING_TIMEOUT_MS) else connection.shell("echo", PING_TIMEOUT_MS)
    }

    /** Sends pointer movement, clicks and keys in order, without waiting for the box to react. */
    fun send(events: List<InputQueue.Event>) {
        if (events.isEmpty()) return
        if (helper != null) {
            helper.send(events.map(::command))
        } else {
            for (key in events.filterIsInstance<InputQueue.Event.Key>()) {
                connection.shell("input keyevent ${if (key.long) "--longpress " else ""}${key.code}")
            }
        }
    }

    /**
     * Presses Backspace [TypingEdit.backspaces] times and then types. Text the key input doesn't
     * know, such as Nepali, is pasted; [CannotTypeException] means that didn't work either.
     */
    fun edit(edit: TypingEdit) {
        if (edit.isEmpty) return
        val typeable = isTypeable(edit.insert)
        if (helper == null) {
            if (!typeable) throw CannotTypeException()
            repeat(edit.backspaces) { connection.shell("input keyevent ${TvKey.Backspace.code}") }
            // "input text" itself turns %s into a space.
            if (edit.insert.isNotEmpty()) connection.shell("input text ${shellQuote(edit.insert.replace(" ", "%s"))}")
            return
        }
        val text = Base64.encode(edit.insert.toByteArray())
        if (typeable) {
            helper.request("edit ${edit.backspaces} $text".trim())
            return
        }
        if (edit.backspaces > 0) helper.request("edit ${edit.backspaces}")
        try {
            helper.request("paste $text")
        } catch (_: TvBoxException) {
            throw CannotTypeException()
        }
    }

    /** Starts the mouse and returns how it works on this box. */
    fun startMouse(wanted: MouseMethod?): MouseMethod {
        if (helper == null) throw TvBoxException("the helper doesn't run on this box")
        val answer = helper.request("mouse ${wanted?.id.orEmpty()}", MOUSE_TIMEOUT_MS).lastOrNull()
        return MouseMethod.entries.firstOrNull { it.id == answer } ?: throw TvBoxException("unknown mouse: $answer")
    }

    fun apps(): List<TvApp> {
        val apps = helper?.request("apps", APPS_TIMEOUT_MS)?.mapNotNull(::parseApp)
            // Added apps, plus the ones the remote has a use for, which may be preinstalled.
            ?: connection.shell("pm list packages -3; pm list packages | grep -E 'youtube|smarttube|nettv|firefox'").lines()
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:").trim() }
                .distinct()
                .map { TvApp(it, activity = null, label = it) }
        return apps.sortedBy { it.label.lowercase() }
    }

    /** The app's icon as a PNG, or null if the box can't provide it. */
    fun icon(app: TvApp): ByteArray? =
        helper?.request("icon ${app.packageName}")?.firstOrNull()?.let { Base64.decode(it) }

    fun launch(app: TvApp) = startActivity(
        if (app.activity != null) {
            "am start -a android.intent.action.MAIN -n ${shellQuote("${app.packageName}/${app.activity}")}"
        } else {
            "monkey -p ${shellQuote(app.packageName)} 1"
        },
    )

    fun openSettings() = startActivity("am start -a android.settings.SETTINGS")

    /** Opens [url] in the app called [packageName]. */
    fun open(url: String, packageName: String) = startActivity(viewCommand(url, packageName))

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
        if ("Error" in printed || "Exception" in printed || "No activities found" in printed) {
            throw TvBoxException(printed.lines().firstOrNull { "Error" in it } ?: "could not open")
        }
    }

    override fun close() = connection.close()

    companion object {
        private const val HELPER_PATH = "/data/local/tmp/nettv-remote-helper.jar"
        private const val HELPER_CLASS = "com.shizuku.nettvremote.helper.Main"
        private const val PING_TIMEOUT_MS = 5_000L
        private const val MOUSE_TIMEOUT_MS = 20_000L
        private const val APPS_TIMEOUT_MS = 20_000L
        private const val SMARTTUBE_ACTIVITY = "com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity"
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

        private fun command(event: InputQueue.Event) = when (event) {
            is InputQueue.Event.Move -> "m ${event.x.toInt()} ${event.y.toInt()}"
            is InputQueue.Event.Scroll -> "w ${event.vertical} ${event.horizontal}"
            is InputQueue.Event.Button -> "b ${if (event.down) 1 else 0}"
            is InputQueue.Event.Key -> "key ${event.code}${if (event.long) " long" else ""}"
        }

        /** [url] comes from outside, so it is checked once more and quoted for the shell. */
        internal fun viewCommand(url: String, packageName: String): String {
            require(url.startsWith("https://") || url.startsWith("http://")) { "not a web link" }
            // SmartTube's filter doesn't list every YouTube address, so name its screen.
            val receiver = if (packageName in SMARTTUBE_PACKAGES) {
                "-n ${shellQuote("$packageName/$SMARTTUBE_ACTIVITY")}"
            } else {
                "-p ${shellQuote(packageName)}"
            }
            return "am start -a android.intent.action.VIEW -d ${shellQuote(url)} $receiver"
        }

        /** Makes [text] one plain word for the shell, whatever is in it. */
        internal fun shellQuote(text: String) = "'" + text.replace("'", "'\\''") + "'"

        /** Parses "PACKAGE/ACTIVITY BASE64(LABEL)". */
        internal fun parseApp(line: String): TvApp? {
            val parts = line.split(' ')
            if (parts.size != 2 || '/' !in parts[0]) return null
            val label = runCatching { Base64.decode(parts[1]).decodeToString() }.getOrNull()
            val packageName = parts[0].substringBefore('/')
            return TvApp(
                packageName = packageName,
                activity = parts[0].substringAfter('/'),
                label = label?.trim().orEmpty().ifEmpty { packageName },
            )
        }
    }
}
