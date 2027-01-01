package com.shizuku.nettvremote

import com.shizuku.nettvremote.adb.AdbStream
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Talks to the small program from :helper that stays running on the box. Several requests can be
 * under way at once, so a click never waits for the app list.
 */
class Helper(private val stream: AdbStream) : Closeable {
    private class Waiting {
        val lines = mutableListOf<String>()
        val answer = CompletableFuture<List<String>>()
    }

    private val reader = stream.input.bufferedReader()
    private val waiting = ConcurrentHashMap<Int, Waiting>()
    private val nextId = AtomicInteger(1)

    @Volatile
    private var closed = false

    init {
        val greeting = reader.readLine()
        if (greeting != "ready") {
            stream.close()
            throw IOException("Helper did not start: $greeting")
        }
        stream.readTimeoutMs = Long.MAX_VALUE
        stream.writeTimeoutMs = WRITE_TIMEOUT_MS
        thread(name = "helper-reader", isDaemon = true, block = ::readAnswers)
    }

    private fun readAnswers() {
        try {
            while (true) {
                val (id, data) = (reader.readLine() ?: break).split(' ', limit = 2).takeIf { it.size == 2 } ?: continue
                val request = waiting[id.toIntOrNull() ?: continue] ?: continue
                when {
                    data == "ok" -> request.answer.complete(request.lines)
                    data.startsWith("err ") ->
                        request.answer.completeExceptionally(TvBoxException(data.removePrefix("err ")))
                    else -> request.lines += data
                }
            }
        } catch (_: IOException) {
            // Connection lost; everyone waiting is told below.
        }
        closed = true
        waiting.values.forEach { it.answer.completeExceptionally(connectionLost()) }
    }

    /** Sends [command] and waits for the answer. */
    fun request(command: String, timeoutMs: Long = ANSWER_TIMEOUT_MS): List<String> {
        val id = nextId.getAndIncrement()
        val request = Waiting()
        waiting[id] = request
        try {
            if (closed) throw connectionLost()
            write("$id $command\n")
            return request.answer.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } catch (e: TimeoutException) {
            throw IOException("The box stopped answering.", e)
        } finally {
            waiting.remove(id)
        }
    }

    /**
     * Sends commands in one go without waiting for answers. Returns as soon as the box has taken
     * the previous message, which is what keeps the pointer from running ahead of the network.
     */
    fun send(commands: List<String>) {
        if (closed) throw connectionLost()
        write(commands.joinToString("") { "0 $it\n" })
    }

    @Synchronized
    private fun write(text: String) = stream.output.write(text.toByteArray())

    override fun close() = stream.close()

    private fun connectionLost() = IOException("The connection was lost.")

    private companion object {
        const val ANSWER_TIMEOUT_MS = 8_000L
        const val WRITE_TIMEOUT_MS = 5_000L
    }
}
