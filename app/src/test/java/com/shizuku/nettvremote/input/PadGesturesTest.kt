package com.shizuku.nettvremote.input

import org.junit.Assert.assertEquals
import org.junit.Test

class PadGesturesTest {
    private val log = mutableListOf<String>()
    private val pointer = PointerGestures(
        move = { x, y -> log += "move ${x.toInt()} ${y.toInt()}" },
        button = { log += if (it) "down" else "up" },
        scroll = { v, h -> log += "scroll $v $h" },
        back = { log += "back" },
    )
    private val swipe = SwipeGestures(
        key = { log += it.name }, ok = { log += "ok" }, longOk = { log += "long" }, back = { log += "back" },
    )

    @Test
    fun tapIsAClick() {
        pointer.onDown(1, 0f, 0f, 0)
        pointer.onMove(1, 3f, 2f, 40)
        pointer.onUp(1, 90)
        assertEquals(listOf("down", "up"), log)
    }

    @Test
    fun oneFingerMoves() {
        pointer.onDown(1, 0f, 0f, 0)
        pointer.onMove(1, 10f, 0f, 10)
        pointer.onMove(1, 30f, 5f, 20)
        pointer.onUp(1, 30)
        assertEquals(listOf("move 20 5"), log)
    }

    @Test
    fun twoFingersTapForBackAndDragToScroll() {
        pointer.onDown(1, 0f, 0f, 0)
        pointer.onDown(2, 50f, 0f, 20)
        pointer.onUp(1, 90)
        pointer.onUp(2, 100)
        assertEquals(listOf("back"), log)
        log.clear()

        pointer.onDown(1, 0f, 0f, 1000)
        pointer.onDown(2, 50f, 0f, 1010)
        for (y in 1..60) {
            pointer.onMove(1, 0f, y.toFloat(), 1010L + y)
            pointer.onMove(2, 50f, y.toFloat(), 1010L + y)
        }
        pointer.onUp(1, 1200)
        pointer.onMove(2, 90f, 60f, 1210)
        pointer.onUp(2, 1220)
        assertEquals(listOf("scroll 1 0", "scroll 1 0"), log)
    }

    @Test
    fun holdThenMoveDragsAndAlwaysLetsGo() {
        pointer.onDown(1, 0f, 0f, 0)
        assertEquals(PadGestures.HOLD_TIME, pointer.nextTime())
        pointer.onTime(PadGestures.HOLD_TIME)
        pointer.onMove(1, 20f, 0f, 500)
        pointer.onCancel()
        assertEquals(listOf("down", "move 20 0", "up"), log)
    }

    @Test
    fun swipesPressArrows() {
        swipe.onDown(1, 0f, 0f, 0)
        swipe.onMove(1, 8f, 0f, 5)
        swipe.onMove(1, 32f, 4f, 10)
        swipe.onUp(1, 20)
        assertEquals(listOf("Right"), log)
        log.clear()

        swipe.onDown(1, 0f, 0f, 100)
        swipe.onMove(1, 0f, -8f, 105)
        swipe.onMove(1, 0f, -130f, 150)
        assertEquals(listOf("Up", "Up", "Up"), log)
        swipe.onTime(swipe.nextTime()!!)
        swipe.onTime(swipe.nextTime()!!)
        assertEquals(5, log.size)
        swipe.onUp(1, 900)
        assertEquals(5, log.size)
    }

    @Test
    fun swipeModeTapsAndHolds() {
        swipe.onDown(1, 0f, 0f, 0)
        swipe.onUp(1, 50)
        swipe.onDown(1, 0f, 0f, 1000)
        swipe.onTime(1000 + PadGestures.HOLD_TIME)
        swipe.onUp(1, 1900)
        assertEquals(listOf("ok", "long"), log)
    }
}
