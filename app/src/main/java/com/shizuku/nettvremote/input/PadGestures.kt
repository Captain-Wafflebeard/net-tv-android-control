package com.shizuku.nettvremote.input

import kotlin.math.abs
import kotlin.math.hypot

/** Turns fingers on the pad into actions. Distances are in dp and times in milliseconds. */
abstract class PadGestures {
    protected class Finger(val startX: Float, val startY: Float, var x: Float = startX, var y: Float = startY)

    protected val fingers = LinkedHashMap<Long, Finger>()
    protected var startTime = 0L
    private var mostFingers = 0
    private var moved = false
    private var held = false

    /** When [onTime] wants to be called next, if no finger moves before that. */
    abstract fun nextTime(): Long?

    fun onDown(id: Long, x: Float, y: Float, time: Long) {
        if (fingers.isEmpty()) {
            startTime = time
            mostFingers = 0
            moved = false
            held = false
            onStart()
        }
        fingers[id] = Finger(x, y)
        mostFingers = maxOf(mostFingers, fingers.size)
    }

    fun onMove(id: Long, x: Float, y: Float, time: Long) {
        val finger = fingers[id] ?: return
        val dx = x - finger.x
        val dy = y - finger.y
        finger.x = x
        finger.y = y
        if (!moved && hypot(x - finger.startX, y - finger.startY) > SLOP) {
            moved = true
            if (!held) return // Swallow the slop, or the pointer would jump.
        }
        if (moved) onDrag(mostFingers, dx, dy, time)
    }

    fun onUp(id: Long, time: Long) {
        fingers.remove(id) ?: return
        if (fingers.isEmpty()) {
            val quick = time - startTime <= TAP_TIME
            onEnd(tappedWith = if (!moved && !held && quick) mostFingers else 0)
        }
    }

    /** The system took the touch away, e.g. because a notification was pulled down. */
    fun onCancel() {
        if (fingers.isEmpty()) return
        fingers.clear()
        onEnd(tappedWith = 0)
    }

    fun onTime(time: Long) {
        if (fingers.isEmpty()) return
        if (canHold() && time - startTime >= HOLD_TIME) {
            held = true
            onHold()
        } else {
            onWait(time)
        }
    }

    /** One finger that hasn't moved yet: it may still become a press-and-hold. */
    protected fun canHold() = !held && !moved && mostFingers == 1

    protected open fun onStart() = Unit
    protected abstract fun onDrag(fingerCount: Int, dx: Float, dy: Float, time: Long)
    protected abstract fun onHold()
    protected open fun onWait(time: Long) = Unit
    protected abstract fun onEnd(tappedWith: Int)

    companion object {
        const val SLOP = 7f
        const val TAP_TIME = 300L
        const val HOLD_TIME = 380L
    }
}

/** A laptop-style touchpad: move, tap, two-finger scroll, two-finger tap, hold and drag. */
class PointerGestures(
    private val move: (Float, Float) -> Unit,
    private val button: (Boolean) -> Unit,
    private val scroll: (vertical: Int, horizontal: Int) -> Unit,
    private val back: () -> Unit,
) : PadGestures() {
    private var dragging = false
    private var restVertical = 0f
    private var restHorizontal = 0f

    override fun nextTime() = if (fingers.isNotEmpty() && canHold()) startTime + HOLD_TIME else null

    override fun onStart() {
        restVertical = 0f
        restHorizontal = 0f
    }

    override fun onDrag(fingerCount: Int, dx: Float, dy: Float, time: Long) {
        if (dragging || fingerCount == 1) {
            move(dx, dy)
        } else if (fingerCount == 2) {
            // Each of the two fingers reports its own half. The page follows the fingers.
            restVertical += dy / 2
            restHorizontal -= dx / 2
            val vertical = (restVertical / SCROLL_STEP).toInt()
            val horizontal = (restHorizontal / SCROLL_STEP).toInt()
            if (vertical != 0 || horizontal != 0) {
                restVertical -= vertical * SCROLL_STEP
                restHorizontal -= horizontal * SCROLL_STEP
                scroll(vertical, horizontal)
            }
        }
    }

    override fun onHold() {
        dragging = true
        button(true)
    }

    override fun onEnd(tappedWith: Int) {
        if (dragging) {
            dragging = false
            button(false)
        } else if (tappedWith == 1) {
            button(true)
            button(false)
        } else if (tappedWith == 2) {
            back()
        }
    }

    private companion object {
        const val SCROLL_STEP = 22f
    }
}

/** Swipes press the arrow keys, tap is OK. Keeping the finger down after a swipe repeats it. */
class SwipeGestures(
    private val key: (Arrow) -> Unit,
    private val ok: () -> Unit,
    private val longOk: () -> Unit,
    private val back: () -> Unit,
) : PadGestures() {
    enum class Arrow { Up, Down, Left, Right }

    private var x = 0f
    private var y = 0f
    private var last: Arrow? = null
    private var repeatAt = 0L

    override fun nextTime() = when {
        fingers.isEmpty() -> null
        canHold() -> startTime + HOLD_TIME
        last != null -> repeatAt
        else -> null
    }

    override fun onStart() {
        x = 0f
        y = 0f
        last = null
    }

    override fun onDrag(fingerCount: Int, dx: Float, dy: Float, time: Long) {
        if (fingerCount != 1) return
        x += dx
        y += dy
        while (true) {
            val step = if (last == null) FIRST_STEP else NEXT_STEP
            val arrow = when {
                abs(x) >= abs(y) && abs(x) >= step -> if (x > 0) Arrow.Right else Arrow.Left
                abs(y) > abs(x) && abs(y) >= step -> if (y > 0) Arrow.Down else Arrow.Up
                else -> return
            }
            // Start the next step from here, so a slightly slanted swipe doesn't turn a corner.
            if (arrow == Arrow.Left || arrow == Arrow.Right) {
                x -= if (x > 0) step else -step
                y = 0f
            } else {
                y -= if (y > 0) step else -step
                x = 0f
            }
            last = arrow
            repeatAt = time + REPEAT_DELAY
            key(arrow)
        }
    }

    override fun onWait(time: Long) {
        val arrow = last ?: return
        if (time < repeatAt) return
        repeatAt = time + REPEAT_TIME
        key(arrow)
    }

    override fun onHold() = longOk()

    override fun onEnd(tappedWith: Int) {
        if (tappedWith == 1) ok() else if (tappedWith == 2) back()
    }

    private companion object {
        const val FIRST_STEP = 22f
        const val NEXT_STEP = 46f
        const val REPEAT_DELAY = 480L
        const val REPEAT_TIME = 130L
    }
}
