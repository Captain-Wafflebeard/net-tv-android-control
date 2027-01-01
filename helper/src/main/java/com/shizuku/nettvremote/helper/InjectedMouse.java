package com.shizuku.nettvremote.helper;

import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.InputDevice;
import android.view.MotionEvent;

/**
 * Last resort: hands mouse events to the app on screen. Android only draws a pointer for real
 * mice, so this draws its own where the box allows it.
 */
final class InjectedMouse implements Pointer.Mouse {
    private final int width;
    private final int height;
    private float x;
    private float y;
    private boolean down;
    private long downTime;
    private DrawnPointer pointer;

    InjectedMouse() throws Exception {
        DisplayMetrics screen = Framework.context().getResources().getDisplayMetrics();
        width = screen.widthPixels;
        height = screen.heightPixels;
        x = width / 2f;
        y = height / 2f;
        inject(MotionEvent.ACTION_HOVER_MOVE, 0, 0);
        try {
            pointer = new DrawnPointer(height);
            pointer.moveTo(x, y);
        } catch (Throwable t) {
            pointer = null; // Still usable, only without seeing where.
        }
    }

    boolean isVisible() {
        return pointer != null;
    }

    @Override
    public void move(int dx, int dy) throws Exception {
        x = Math.max(0, Math.min(width - 1, x + dx));
        y = Math.max(0, Math.min(height - 1, y + dy));
        if (pointer != null) pointer.moveTo(x, y);
        inject(down ? MotionEvent.ACTION_MOVE : MotionEvent.ACTION_HOVER_MOVE, 0, 0);
    }

    @Override
    public void button(boolean pressed) throws Exception {
        if (pressed == down) return;
        down = pressed;
        if (pressed) downTime = SystemClock.uptimeMillis();
        inject(pressed ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, 0, 0);
    }

    @Override
    public void scroll(int vertical, int horizontal) throws Exception {
        inject(MotionEvent.ACTION_SCROLL, vertical, horizontal);
    }

    private void inject(int action, float vertical, float horizontal) throws Exception {
        long now = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
        pointer.id = 0;
        pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords place = new MotionEvent.PointerCoords();
        place.x = x;
        place.y = y;
        place.pressure = down ? 1 : 0;
        place.size = 1;
        place.setAxisValue(MotionEvent.AXIS_VSCROLL, vertical);
        place.setAxisValue(MotionEvent.AXIS_HSCROLL, horizontal);
        MotionEvent event = MotionEvent.obtain(down ? downTime : now, now, action, 1,
                new MotionEvent.PointerProperties[] {pointer}, new MotionEvent.PointerCoords[] {place},
                0, down ? MotionEvent.BUTTON_PRIMARY : 0, 1, 1, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        try {
            Framework.inject(event);
        } finally {
            event.recycle();
        }
    }

    @Override
    public void close() throws Exception {
        if (pointer != null) pointer.remove();
    }
}
