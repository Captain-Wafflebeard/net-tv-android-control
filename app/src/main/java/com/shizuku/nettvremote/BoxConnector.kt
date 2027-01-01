package com.shizuku.nettvremote

import android.content.Context
import android.os.Build
import com.shizuku.nettvremote.adb.AdbConnection
import com.shizuku.nettvremote.adb.AdbKey
import com.shizuku.nettvremote.adb.AdbNotAllowedException
import com.shizuku.nettvremote.adb.AdbNotAnsweringException
import java.io.File
import java.net.ConnectException
import java.net.Socket
import kotlin.concurrent.thread

/** Why the box can't be used right now. Each needs different advice. */
enum class Problem {
    /** This phone isn't on Wi-Fi. */
    NoWifi,

    /** Nothing at that address: off, unplugged, or the address has changed. */
    Unreachable,

    /** The box is there but refuses: USB debugging is off. */
    DebuggingOff,

    /** The port is open but adb behind it says nothing. Only restarting the box helps. */
    NotAnswering,

    /** Nobody pressed OK on the TV, or somebody pressed Cancel. */
    NotAllowed,

    /** Connected, but something unexpected went wrong. */
    Other,
}

class BoxProblemException(val problem: Problem, cause: Throwable) : Exception(cause)

class ConnectedBox(val box: TvBox, val connection: AdbConnection, val name: String)

/** Opens the connection to the box. One at a time: the caller closes the old one first. */
class BoxConnector(private val context: Context, private val network: HomeNetwork) {
    @Volatile
    private var connecting: Socket? = null

    /** Blocks until connected. Throws [BoxProblemException]. */
    fun connect(address: String, onWaitingForTv: () -> Unit): ConnectedBox {
        try {
            val connection = AdbConnection.connect(
                host = address.substringBefore(':'),
                port = address.substringAfter(':', "").toIntOrNull() ?: AdbConnection.DEFAULT_PORT,
                key = AdbKey.loadOrCreate(File(context.filesDir, "adbkey")),
                keyName = "nettv-remote@${Build.MODEL.replace(Regex("[^A-Za-z0-9_.-]"), "-")}",
                socketFactory = network.socketFactory(),
                onSocket = { connecting = it },
                onWaitingForApproval = onWaitingForTv,
            )
            try {
                val helper = context.assets.open("helper.jar").use { it.readBytes() }
                val name = connection.shell("getprop ro.product.model").trim()
                return ConnectedBox(TvBox(connection, helper), connection, name)
            } catch (e: Exception) {
                connection.close()
                throw e
            }
        } catch (e: Exception) {
            throw BoxProblemException(problemFor(e), e)
        } finally {
            connecting = null
        }
    }

    /** Stops a [connect] that is under way on another thread. */
    fun abort() {
        val socket = connecting ?: return
        thread { runCatching { socket.close() } }
    }

    private fun problemFor(e: Exception): Problem = when {
        e is AdbNotAllowedException -> Problem.NotAllowed
        e is AdbNotAnsweringException -> Problem.NotAnswering
        !network.hasWifi() -> Problem.NoWifi
        e is ConnectException && "refused" in e.message.orEmpty().lowercase() -> Problem.DebuggingOff
        e is java.net.SocketTimeoutException || e is java.net.NoRouteToHostException ||
            e is ConnectException || e is java.net.UnknownHostException -> Problem.Unreachable
        else -> Problem.Other
    }
}
