package com.shizuku.nettvremote.helper;

import java.io.IOException;

/** The mouse on the TV. Which way of making one works depends on the box, so this tries them. */
final class Pointer {
    interface Mouse {
        void move(int x, int y) throws Exception;

        void button(boolean down) throws Exception;

        void scroll(int vertical, int horizontal) throws Exception;

        void close() throws Exception;
    }

    private static final String[] METHODS = {"uhid", "evdev", "drawn"};

    private volatile Mouse mouse;

    /**
     * Starts the method called wanted, or the first one that works if it is empty. Returns its
     * name, or "invisible" if the mouse works but the TV can't show where it is.
     */
    synchronized String start(String wanted) throws Exception {
        close();
        StringBuilder problems = new StringBuilder();
        for (String method : METHODS) {
            if (!wanted.isEmpty() && !wanted.equals(method)) continue;
            try {
                mouse = open(method);
                return mouse instanceof InjectedMouse && !((InjectedMouse) mouse).isVisible()
                        ? "invisible" : method;
            } catch (Throwable t) {
                problems.append(method).append(": ").append(Main.describe(t)).append("; ");
            }
        }
        throw new IOException(problems.toString());
    }

    private static Mouse open(String method) throws Exception {
        switch (method) {
            case "uhid":
                return new UhidMouse();
            case "evdev":
                return new EvdevMouse();
            default:
                return new InjectedMouse();
        }
    }

    void move(int x, int y) throws Exception {
        Mouse target = mouse;
        if (target != null) target.move(x, y);
    }

    void button(boolean down) throws Exception {
        Mouse target = mouse;
        if (target != null) target.button(down);
    }

    void scroll(int vertical, int horizontal) throws Exception {
        Mouse target = mouse;
        if (target != null) target.scroll(vertical, horizontal);
    }

    synchronized void close() {
        Mouse old = mouse;
        mouse = null;
        if (old == null) return;
        try {
            old.button(false);
            old.close();
        } catch (Exception ignored) {
            // It is going away in any case.
        }
    }
}
