package com.shizuku.nettvremote.adb

import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import kotlin.concurrent.thread

/** The box refused us, or nobody pressed OK on the TV in time. */
class AdbNotAllowedException(message: String) : IOException(message)

/** The box accepted the connection but never said anything: its adb service is stuck. */
class AdbNotAnsweringException(cause: Throwable) : IOException("adb on the box doesn't answer", cause)

/**
 * A minimal adb client: the same thing "adb connect IP:5555" does on a PC, over a plain TCP
 * socket. All calls block, so use it from a background thread.
 */
class AdbConnection private constructor(private val socket: Socket) : Closeable {
    private val input = DataInputStream(socket.getInputStream().buffered())
    private val output = socket.getOutputStream()
    private val streams = ConcurrentHashMap<Int, AdbStream>()
    private val nextId = AtomicInteger(1)
    private var maxPayload = 4096

    @Volatile
    var isOpen = true
        private set

    /** Called once, from a background thread, when the connection ends for any reason. */
    @Volatile
    var onClosed: () -> Unit = {}

    private fun handshake(key: AdbKey, keyName: String, onWaitingForApproval: () -> Unit) {
        socket.soTimeout = REPLY_TIMEOUT_MS
        send(CNXN, VERSION, MAX_PAYLOAD, "host::\u0000".toByteArray())
        var signatureSent = false
        var keySent = false
        var answered = false
        while (true) {
            val message = try {
                receive()
            } catch (e: SocketTimeoutException) {
                if (keySent) throw AdbNotAllowedException("Nobody pressed OK on the TV.")
                if (answered) throw e
                throw AdbNotAnsweringException(e)
            } catch (e: EOFException) {
                if (keySent) throw AdbNotAllowedException("The TV refused the connection.")
                if (answered) throw e
                throw AdbNotAnsweringException(e)
            } catch (e: SocketException) {
                if (answered) throw e
                throw AdbNotAnsweringException(e)
            }
            answered = true
            when (message.command) {
                CNXN -> {
                    maxPayload = message.arg1.coerceIn(4096, MAX_PAYLOAD)
                    return
                }
                AUTH -> if (message.arg0 == AUTH_TOKEN) {
                    if (!signatureSent) {
                        signatureSent = true
                        send(AUTH, AUTH_SIGNATURE, 0, key.sign(message.payload))
                    } else if (!keySent) {
                        // The box doesn't know this phone yet: it now shows "Allow USB debugging?".
                        keySent = true
                        send(AUTH, AUTH_PUBLIC_KEY, 0, key.publicKeyMessage(keyName))
                        socket.soTimeout = APPROVAL_TIMEOUT_MS
                        onWaitingForApproval()
                    }
                }
                STLS -> throw IOException("This box only accepts paired wireless debugging, which this app can't do.")
            }
        }
    }

    private fun startReader() {
        socket.soTimeout = 0
        thread(name = "adb-reader", isDaemon = true) {
            try {
                while (true) dispatch(receive())
            } catch (_: IOException) {
                // Connection lost or closed; close() below tells everyone who is waiting.
            } finally {
                close()
            }
        }
    }

    private fun dispatch(message: Message) {
        val stream = streams[message.arg1]
        when (message.command) {
            OKAY -> stream?.onReady(message.arg0)
            WRTE -> if (stream != null) {
                stream.onData(message.payload)
                send(OKAY, message.arg1, message.arg0)
            } else {
                send(CLSE, message.arg1, message.arg0)
            }
            CLSE -> if (stream != null) {
                streams.remove(message.arg1)
                stream.onClosed()
            }
        }
    }

    /** Opens a service on the box, e.g. "exec:ls" or "sync:". */
    fun open(service: String): AdbStream {
        val stream = AdbStream(this, nextId.getAndIncrement(), maxPayload)
        streams[stream.localId] = stream
        // close() may have already gone through the list, so check after adding to it.
        if (!isOpen) stream.onClosed()
        try {
            send(OPEN, stream.localId, 0, "$service\u0000".toByteArray())
            stream.awaitReady()
        } catch (e: IOException) {
            streams.remove(stream.localId)
            throw e
        }
        return stream
    }

    /** Runs a command on the box and returns everything it printed. */
    fun shell(command: String, timeoutMs: Long = AdbStream.TIMEOUT_MS): String =
        open("exec:$command 2>&1").use {
            it.readTimeoutMs = timeoutMs
            it.input.readBytes().decodeToString()
        }

    /** Copies a file to the box ("adb push"). [onProgress] gets the number of bytes sent so far. */
    fun push(data: InputStream, remotePath: String, onProgress: (Long) -> Unit = {}) {
        open("sync:").use { stream ->
            fun request(id: String, value: Int, body: ByteArray = ByteArray(0)) =
                stream.output.write(
                    ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
                        .put(id.toByteArray()).putInt(value).put(body).array(),
                )

            val target = "$remotePath,${"100644".toInt(8)}".toByteArray()
            request("SEND", target.size, target)
            val buffer = ByteArray(SYNC_CHUNK)
            var sent = 0L
            while (true) {
                val count = data.read(buffer)
                if (count < 0) break
                request("DATA", count, buffer.copyOf(count))
                sent += count
                onProgress(sent)
            }
            request("DONE", (System.currentTimeMillis() / 1000).toInt())

            val reply = DataInputStream(stream.input)
            val id = ByteArray(4).also(reply::readFully).decodeToString()
            val length = Integer.reverseBytes(reply.readInt())
            if (id != "OKAY") {
                val reason = ByteArray(length.coerceIn(0, 1024)).also(reply::readFully)
                throw IOException("Copy to the box failed: ${reason.decodeToString()}")
            }
            request("QUIT", 0)
        }
    }

    internal fun forget(stream: AdbStream) {
        streams.remove(stream.localId)
    }

    internal fun send(command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)) {
        val packet = ByteBuffer.allocate(HEADER_SIZE + payload.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command).putInt(arg0).putInt(arg1)
            .putInt(payload.size)
            .putInt(payload.sumOf { it.toInt() and 0xff })
            .putInt(command.inv())
            .put(payload)
            .array()
        synchronized(output) {
            output.write(packet)
            output.flush()
        }
    }

    private fun receive(): Message {
        val header = ByteArray(HEADER_SIZE).also(input::readFully)
        val fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = fields.getInt()
        val arg0 = fields.getInt()
        val arg1 = fields.getInt()
        val length = fields.getInt()
        fields.getInt() // checksum; TCP already guarantees intact data
        if (fields.getInt() != command.inv() || length !in 0..MAX_PAYLOAD) {
            throw IOException("This device doesn't speak adb.")
        }
        return Message(command, arg0, arg1, ByteArray(length).also(input::readFully))
    }

    /** Closes what is open on the box first, so that nothing is left running there. */
    override fun close() {
        synchronized(this) {
            if (!isOpen) return
            isOpen = false
        }
        // If the network is gone these messages can get stuck, and closing the socket frees them.
        val goodbye = thread(name = "adb-goodbye", isDaemon = true) {
            streams.values.toList().forEach { it.close() }
            // "No more data" lets the box finish by itself instead of finding a broken connection.
            runCatching { socket.shutdownOutput() }
        }
        goodbye.join(GOODBYE_TIMEOUT_MS)
        runCatching { socket.close() }
        streams.values.toList().forEach { it.onClosed() }
        streams.clear()
        onClosed()
    }

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val payload: ByteArray)

    companion object {
        const val DEFAULT_PORT = 5555

        private const val VERSION = 0x01000000
        private const val MAX_PAYLOAD = 256 * 1024
        private const val HEADER_SIZE = 24
        private const val SYNC_CHUNK = 32 * 1024
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val REPLY_TIMEOUT_MS = 8_000
        private const val GOODBYE_TIMEOUT_MS = 700L
        private const val APPROVAL_TIMEOUT_MS = 90_000

        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_PUBLIC_KEY = 3

        private val CNXN = command("CNXN")
        private val AUTH = command("AUTH")
        private val STLS = command("STLS")
        private val OPEN = command("OPEN")
        internal val OKAY = command("OKAY")
        internal val CLSE = command("CLSE")
        internal val WRTE = command("WRTE")

        private fun command(name: String) =
            ByteBuffer.wrap(name.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getInt()

        /**
         * Connects and signs in. [onSocket] receives the socket straight away so the caller can
         * cancel by closing it; [onWaitingForApproval] is called when the TV shows its prompt.
         */
        fun connect(
            host: String,
            port: Int,
            key: AdbKey,
            keyName: String,
            socketFactory: SocketFactory = SocketFactory.getDefault(),
            onSocket: (Socket) -> Unit = {},
            onWaitingForApproval: () -> Unit = {},
        ): AdbConnection {
            val socket = socketFactory.createSocket()
            onSocket(socket)
            try {
                socket.tcpNoDelay = true
                socket.keepAlive = true
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                val connection = AdbConnection(socket)
                connection.handshake(key, keyName, onWaitingForApproval)
                connection.startReader()
                return connection
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }
    }
}

/** One open service on the box, usable as a pair of ordinary streams. */
class AdbStream internal constructor(
    private val connection: AdbConnection,
    internal val localId: Int,
    private val maxPayload: Int,
) : Closeable {
    private val received = LinkedBlockingQueue<ByteArray>()
    private val lock = Object()
    private var remoteId = 0
    private var ready = false
    private var closed = false

    internal fun onReady(remote: Int) = synchronized(lock) {
        remoteId = remote
        ready = true
        lock.notifyAll()
    }

    internal fun onData(data: ByteArray) {
        if (data.isNotEmpty()) received.put(data)
    }

    internal fun onClosed() {
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
        received.put(END)
    }

    /** Waits until the box has taken the previous message (adb allows one at a time). */
    internal fun awaitReady() = synchronized(lock) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(writeTimeoutMs)
        while (!ready && !closed) {
            val left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (left <= 0) throw SocketTimeoutException("The box stopped answering.")
            lock.wait(left)
        }
        if (closed) throw IOException("The box closed the connection.")
    }

    val output = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()))

        override fun write(b: ByteArray, off: Int, len: Int) {
            for (start in off until off + len step maxPayload) {
                awaitReady()
                synchronized(lock) { ready = false }
                val end = minOf(start + maxPayload, off + len)
                connection.send(AdbConnection.WRTE, localId, remoteId, b.copyOfRange(start, end))
            }
        }
    }

    /**
     * Data from the box. A read that gets nothing for [readTimeoutMs] throws
     * [SocketTimeoutException], which is how a box that lost power or Wi-Fi is noticed.
     */
    val input = object : InputStream() {
        private var current = ByteArray(0)
        private var position = 0

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (position == current.size) {
                val next = received.poll(readTimeoutMs, TimeUnit.MILLISECONDS)
                    ?: throw SocketTimeoutException("The box stopped answering.")
                if (next === END) {
                    received.put(END) // stay at the end for later reads
                    return -1
                }
                current = next
                position = 0
            }
            val count = minOf(len, current.size - position)
            current.copyInto(b, off, position, position + count)
            position += count
            return count
        }
    }

    @Volatile
    var readTimeoutMs = TIMEOUT_MS

    /** How long the box may take to accept a message before the connection counts as lost. */
    @Volatile
    var writeTimeoutMs = TIMEOUT_MS

    override fun close() {
        connection.forget(this)
        val sayGoodbye = synchronized(lock) { !closed && remoteId != 0 }
        onClosed()
        if (sayGoodbye) runCatching { connection.send(AdbConnection.CLSE, localId, remoteId) }
    }

    internal companion object {
        const val TIMEOUT_MS = 20_000L
        private val END = ByteArray(0)
    }
}
