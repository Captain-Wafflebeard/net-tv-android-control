package com.shizuku.nettvremote.helper;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

final class Keys {
    private Keys() {
    }

    static void press(int keyCode, boolean longPress) throws Exception {
        long now = SystemClock.uptimeMillis();
        send(now, KeyEvent.ACTION_DOWN, keyCode, 0, 0);
        if (longPress) send(now, KeyEvent.ACTION_DOWN, keyCode, 1, KeyEvent.FLAG_LONG_PRESS);
        send(now, KeyEvent.ACTION_UP, keyCode, 0, 0);
    }

    private static void send(long time, int action, int keyCode, int repeat, int flags)
            throws Exception {
        Framework.inject(new KeyEvent(time, time, action, keyCode, repeat, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags, InputDevice.SOURCE_KEYBOARD));
    }

    static void type(String text) throws Exception {
        KeyEvent[] events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
                .getEvents(text.toCharArray());
        if (events == null) {
            throw new IllegalArgumentException("unsupported characters");
        }
        for (KeyEvent event : events) {
            Framework.inject(KeyEvent.changeTimeRepeat(event, SystemClock.uptimeMillis(), 0));
        }
    }
}
