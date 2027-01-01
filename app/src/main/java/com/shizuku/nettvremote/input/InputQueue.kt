package com.shizuku.nettvremote.input

import kotlin.math.truncate

/**
 * Pointer movement and button presses waiting to be sent to the box.
 *
 * Movement that piles up while the previous message is on its way is added together, so the
 * pointer never lags behind the finger. Clicks and keys are never merged or dropped, and stay in
 * order with the movement around them.
 */
class InputQueue {
    sealed interface Event {
        data class Move(val x: Float, val y: Float) : Event
        data class Scroll(val vertical: Int, val horizontal: Int) : Event
        data class Button(val down: Boolean) : Event
        data class Key(val code: Int, val long: Boolean = false) : Event
    }

    private val events = ArrayDeque<Event>()

    // The box moves in whole steps; what is left over is kept for the next movement.
    private var restX = 0f
    private var restY = 0f

    @Synchronized
    fun add(event: Event) {
        val last = events.lastOrNull()
        if (event is Event.Move && last is Event.Move) {
            events[events.lastIndex] = Event.Move(last.x + event.x, last.y + event.y)
        } else if (event is Event.Scroll && last is Event.Scroll) {
            events[events.lastIndex] =
                Event.Scroll(last.vertical + event.vertical, last.horizontal + event.horizontal)
        } else {
            events += event
        }
    }

    /** Adds a repeat from a held button, unless presses are already waiting. */
    @Synchronized
    fun addRepeat(key: Event.Key) {
        if (events.count { it is Event.Key } < MAX_WAITING_REPEATS) events += key
    }

    /** Takes everything that is waiting. Movement comes back in whole steps. */
    @Synchronized
    fun drain(): List<Event> {
        val result = events.mapNotNull { event ->
            if (event !is Event.Move) return@mapNotNull event
            restX += event.x
            restY += event.y
            val x = truncate(restX)
            val y = truncate(restY)
            restX -= x
            restY -= y
            Event.Move(x, y).takeIf { x != 0f || y != 0f }
        }
        events.clear()
        return result
    }

    @Synchronized
    fun clear() {
        events.clear()
        restX = 0f
        restY = 0f
    }

    private companion object {
        const val MAX_WAITING_REPEATS = 3
    }
}
