package com.shizuku.nettvremote.helper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Set;

/**
 * Borrows an input device the box already has, such as the "aml_keypad" of Amlogic boxes, which
 * also reports mouse movement. Events written to it look as if the device itself had sent them.
 */
final class EvdevMouse implements Pointer.Mouse {
    private static final int EV_SYN = 0, EV_KEY = 1, EV_REL = 2;
    private static final int REL_X = 0, REL_Y = 1, REL_HWHEEL = 6, REL_WHEEL = 8;
    private static final int BTN_LEFT = 0x110;

    private final RandomAccessFile device;
    private final Set<Integer> axes = new HashSet<>();

    EvdevMouse() throws IOException {
        device = new RandomAccessFile(findDevice(), "rw");
    }

    /** Looks for a device with X, Y and a left button, which is what Android calls a mouse. */
    private String findDevice() throws IOException {
        Process process = new ProcessBuilder("getevent", "-p").redirectErrorStream(true).start();
        BufferedReader lines = new BufferedReader(new InputStreamReader(process.getInputStream()));
        String path = null;
        Set<Integer> keys = new HashSet<>();
        Set<Integer> current = null;
        String line;
        try {
            while ((line = lines.readLine()) != null) {
                if (line.startsWith("add device")) {
                    if (isMouse(path, keys)) return path;
                    path = line.substring(line.indexOf("/dev/"));
                    keys.clear();
                    axes.clear();
                    current = null;
                    continue;
                }
                // "    KEY (0001): 0110  0111" or "    REL (0002): 0000  0001", then more
                // lines with only numbers.
                int colon = line.indexOf("): ");
                if (colon >= 0) {
                    current = line.contains("KEY (") ? keys : line.contains("REL (") ? axes : null;
                    line = line.substring(colon + 3);
                } else if (!line.matches("[\\s0-9a-f*]+")) {
                    current = null;
                }
                if (current == null) continue;
                for (String code : line.trim().split("[\\s*]+")) {
                    if (!code.isEmpty()) current.add(Integer.parseInt(code, 16));
                }
            }
            if (isMouse(path, keys)) return path;
        } finally {
            process.destroy();
        }
        throw new IOException("no device with a pointer and a left button");
    }

    private boolean isMouse(String path, Set<Integer> keys) {
        return path != null && keys.contains(BTN_LEFT) && axes.contains(REL_X) && axes.contains(REL_Y);
    }

    @Override
    public void move(int x, int y) throws IOException {
        write(new int[][] {{EV_REL, REL_X, x}, {EV_REL, REL_Y, y}});
    }

    @Override
    public void button(boolean down) throws IOException {
        write(new int[][] {{EV_KEY, BTN_LEFT, down ? 1 : 0}});
    }

    @Override
    public void scroll(int vertical, int horizontal) throws IOException {
        if (vertical != 0 && axes.contains(REL_WHEEL)) {
            write(new int[][] {{EV_REL, REL_WHEEL, vertical}});
        }
        if (horizontal != 0 && axes.contains(REL_HWHEEL)) {
            write(new int[][] {{EV_REL, REL_HWHEEL, horizontal}});
        }
    }

    /** struct input_event: time (two longs, filled in by the kernel), type, code, value. */
    private synchronized void write(int[][] events) throws IOException {
        int timeSize = android.os.Process.is64Bit() ? 16 : 8;
        ByteBuffer buffer = ByteBuffer.allocate((events.length + 1) * (timeSize + 8))
                .order(ByteOrder.nativeOrder());
        for (int i = 0; i <= events.length; i++) {
            int[] event = i < events.length ? events[i] : new int[] {EV_SYN, 0, 0};
            buffer.position(buffer.position() + timeSize);
            buffer.putShort((short) event[0]).putShort((short) event[1]).putInt(event[2]);
        }
        device.write(buffer.array());
    }

    @Override
    public void close() throws IOException {
        device.close();
    }
}
