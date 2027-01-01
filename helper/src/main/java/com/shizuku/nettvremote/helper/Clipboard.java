package com.shizuku.nettvremote.helper;

import android.content.ClipData;
import android.content.ClipDescription;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.lang.reflect.Method;

/** Puts text on the TV's clipboard and presses Paste: the way in for other scripts. */
final class Clipboard {
    private Clipboard() {
    }

    static void paste(String text) throws Exception {
        Object clipboard = Framework.service("clipboard", "android.content.IClipboard");
        String label = "NETTV Remote " + SystemClock.elapsedRealtimeNanos();
        call(clipboard, "setPrimaryClip", ClipData.newPlainText(label, text));
        // The system drops a clip it doesn't allow without saying so. Pasting then would put
        // in whatever was copied before. Only the label is read back, because Android doesn't
        // let root read the text.
        ClipDescription now = (ClipDescription) call(clipboard, "getPrimaryClipDescription", null);
        if (now == null || !label.contentEquals(String.valueOf(now.getLabel()))) {
            throw new IllegalStateException("clipboard is not available");
        }
        Keys.press(KeyEvent.KEYCODE_PASTE, false);
    }

    /** Later Android versions added more arguments: names first, then user and device numbers. */
    private static Object call(Object service, String name, ClipData clip) throws Exception {
        for (Method method : service.getClass().getMethods()) {
            if (!method.getName().equals(name)) continue;
            Class<?>[] types = method.getParameterTypes();
            Object[] args = new Object[types.length];
            boolean named = false;
            for (int i = 0; i < types.length; i++) {
                if (types[i] == ClipData.class) {
                    args[i] = clip;
                } else if (types[i] == String.class && !named) {
                    args[i] = Framework.callingPackage();
                    named = true;
                } else if (types[i] == int.class) {
                    args[i] = 0;
                }
            }
            return method.invoke(service, args);
        }
        throw new NoSuchMethodException(name);
    }
}
