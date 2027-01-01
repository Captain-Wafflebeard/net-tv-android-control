package com.shizuku.nettvremote.adb

import com.shizuku.nettvremote.Helper
import com.shizuku.nettvremote.TvBoxException
import java.io.DataInputStream
import java.io.IOException
import java.net.ConnectException
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real client against a small stand-in for the box's adb service. */
class AdbConnectionTest {
    private val key = AdbKey(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private)
    private val server = ServerSocket(0)

    private class Peer(private val socket: Socket) {
        private val input = DataInputStream(socket.getInputStream())

        fun read(): Triple<String, IntArray, ByteArray> {
            val header = ByteArray(24).also(input::readFully)
            val fields = ByteBuffer.wrap(header, 4, 20).order(ByteOrder.LITTLE_ENDIAN)
            val numbers = IntArray(3) { fields.getInt() }
            return Triple(header.decodeToString(0, 4), numbers, ByteArray(numbers[2]).also(input::readFully))
        }

        fun write(command: String, arg0: Int, arg1: Int, data: ByteArray = ByteArray(0)) {
            val name = ByteBuffer.wrap(command.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getInt()
            socket.getOutputStream().write(
                ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(name).putInt(arg0).putInt(arg1).putInt(data.size).putInt(0).putInt(name.inv())
                    .put(data).array(),
            )
        }

        fun welcome() {
            read()
            write("CNXN", 0x01000000, 4096, "device::".toByteArray())
        }
    }

    private fun box(talk: Peer.() -> Unit) = thread(isDaemon = true) {
        runCatching { server.accept().use { Peer(it).talk() } }
    }

    private fun connect(onWaiting: () -> Unit = {}) =
        AdbConnection.connect("127.0.0.1", server.localPort, key, "test", onWaitingForApproval = onWaiting)

    @After
    fun tearDown() = server.close()

    /** The port is open, but adb behind it hangs: needs other advice than an unreachable box. */
    @Test
    fun aSilentBoxIsRecognised() {
        box { Thread.sleep(20_000) }
        assertThrows(AdbNotAnsweringException::class.java) { connect() }
    }

    @Test
    fun aBoxThatHangsUpStraightAwayIsNotAnsweringEither() {
        box { }
        assertThrows(AdbNotAnsweringException::class.java) { connect() }
    }

    @Test
    fun aClosedPortIsARefusal() {
        val port = server.localPort
        server.close()
        assertThrows(ConnectException::class.java) { AdbConnection.connect("127.0.0.1", port, key, "test") }
    }

    /** An unknown phone: the signature is turned down, then somebody presses OK on the TV. */
    @Test
    fun waitsForPermissionOnTheTv() {
        val asked = CountDownLatch(1)
        var sentKey = ""
        box {
            read()
            write("AUTH", 1, 0, ByteArray(20))
            read()
            write("AUTH", 1, 0, ByteArray(20))
            sentKey = read().third.decodeToString()
            asked.await(3, TimeUnit.SECONDS)
            write("CNXN", 0x01000000, 4096, "device::".toByteArray())
            Thread.sleep(500)
        }
        connect(onWaiting = asked::countDown).close()
        assertEquals(0, asked.count)
        assertEquals(key.publicKeyMessage("test").decodeToString(), sentKey)
    }

    @Test
    fun aRefusalOnTheTvIsRecognised() {
        box {
            read()
            write("AUTH", 1, 0, ByteArray(20))
            read()
            write("AUTH", 1, 0, ByteArray(20))
            read()
        }
        assertThrows(AdbNotAllowedException::class.java) { connect() }
    }

    @Test
    fun helperAnswersOutOfOrderAndClosesCleanly() {
        val goodbye = CountDownLatch(1)
        box {
            welcome()
            val stream = read().second[0]
            write("OKAY", 9, stream)
            write("WRTE", 9, stream, "ready\n".toByteArray())
            val requests = mutableListOf<String>()
            while (true) {
                val (command, _, data) = read()
                if (command == "WRTE") {
                    write("OKAY", 9, stream)
                    requests += data.decodeToString().trim()
                    if (requests.size == 3) {
                        // The slow one is answered last, and in pieces.
                        write("WRTE", 9, stream, "2 err nope\n1 on".toByteArray())
                        write("WRTE", 9, stream, "e\n1 ok\n".toByteArray())
                    }
                } else if (command == "CLSE") {
                    goodbye.countDown()
                    return@box
                }
            }
        }
        val connection = connect()
        val helper = Helper(connection.open("exec:x"))
        var apps = emptyList<String>()
        val slow = thread { apps = helper.request("apps") }
        Thread.sleep(200)
        val fast = thread { assertThrows(TvBoxException::class.java) { helper.request("bad") } }
        Thread.sleep(200)
        helper.send(listOf("m 1 2", "b 1"))
        slow.join(3000)
        fast.join(3000)
        assertEquals(listOf("one"), apps)

        val closed = CountDownLatch(1)
        connection.onClosed = closed::countDown
        connection.close()
        assertTrue("the box was told", goodbye.await(3, TimeUnit.SECONDS))
        assertTrue(closed.await(1, TimeUnit.SECONDS))
        assertThrows(IOException::class.java) { helper.request("ping") }
    }

    @Test
    fun aLostConnectionEndsWaitingRequests() {
        box {
            welcome()
            val stream = read().second[0]
            write("OKAY", 9, stream)
            write("WRTE", 9, stream, "ready\n".toByteArray())
            read()
            read()
        }
        val connection = connect()
        val closed = CountDownLatch(1)
        connection.onClosed = closed::countDown
        val helper = Helper(connection.open("exec:x"))
        assertThrows(IOException::class.java) { helper.request("apps") }
        assertTrue(closed.await(2, TimeUnit.SECONDS))
    }
}
