package com.shizuku.nettvremote.input

import com.shizuku.nettvremote.input.InputQueue.Event.Button
import com.shizuku.nettvremote.input.InputQueue.Event.Key
import com.shizuku.nettvremote.input.InputQueue.Event.Move
import com.shizuku.nettvremote.input.InputQueue.Event.Scroll
import org.junit.Assert.assertEquals
import org.junit.Test

class InputQueueTest {
    private val queue = InputQueue()

    @Test
    fun waitingMovesAreCombined() {
        repeat(100) { queue.add(Move(1f, -2f)) }
        assertEquals(listOf(Move(100f, -200f)), queue.drain())
        assertEquals(emptyList<Any>(), queue.drain())
    }

    @Test
    fun clicksAreNeverDroppedOrReordered() {
        queue.add(Move(3f, 0f))
        repeat(50) {
            queue.add(Button(true))
            queue.add(Button(false))
        }
        queue.add(Move(1f, 1f))
        queue.add(Move(1f, 1f))
        queue.add(Key(4))
        val sent = queue.drain()
        assertEquals(Move(3f, 0f), sent.first())
        assertEquals(List(50) { listOf(Button(true), Button(false)) }.flatten(), sent.subList(1, 101))
        assertEquals(listOf(Move(2f, 2f), Key(4)), sent.takeLast(2))
    }

    @Test
    fun slowMovementAddsUp() {
        var total = 0f
        repeat(10) {
            queue.add(Move(0.25f, 0f))
            total += queue.drain().filterIsInstance<Move>().sumOf { it.x.toDouble() }.toFloat()
        }
        assertEquals(2f, total)
    }

    @Test
    fun scrollingIsCombined() {
        queue.add(Scroll(1, 0))
        queue.add(Scroll(2, -1))
        assertEquals(listOf(Scroll(3, -1)), queue.drain())
    }

    @Test
    fun heldButtonsDontPileUpButTapsAlwaysCount() {
        repeat(20) { queue.addRepeat(Key(19)) }
        queue.add(Key(23))
        val sent = queue.drain()
        assertEquals(4, sent.size)
        assertEquals(Key(23), sent.last())
    }
}
