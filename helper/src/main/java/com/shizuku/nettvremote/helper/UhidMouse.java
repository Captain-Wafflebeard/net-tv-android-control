package com.shizuku.nettvremote.helper;

import android.os.Process;
import android.os.SystemClock;
import android.view.InputDevice;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * A virtual USB-style mouse, made through the kernel's /dev/uhid. To the box it is a real mouse,
 * so Android draws the pointer.
 *
 * Android's own "hid" command does the same, but the one in Android 7.1 crashes before it opens
 * /dev/uhid (it loads a second, uninitialised copy of libandroid_runtime). So this writes the
 * same messages, struct uhid_event from linux/uhid.h, itself. Kernels before 3.15 only know the
 * older messages, which the "hid" command of Android 7.1 uses as well.
 */
final class UhidMouse implements Pointer.Mouse {
    private static final String NAME = "NETTV Remote mouse";
    private static final long START_TIMEOUT_MS = 3_000;

    private static final int DESTROY = 1, OLD_CREATE = 0, OLD_INPUT = 8, CREATE = 11, INPUT = 12;
    private static final int OLD_INPUT_DATA = 4096;
    private static final int BUS_USB = 3, VENDOR = 0x1209, PRODUCT = 1;

    /** Buttons, X and Y (16 bits each), wheel, sideways wheel. */
    private static final int REPORT_SIZE = 7;
    private static final int[] DESCRIPTOR = {
            0x05, 0x01,             // Usage Page (Generic Desktop)
            0x09, 0x02,             // Usage (Mouse)
            0xA1, 0x01,             // Collection (Application)
            0x09, 0x01,             //   Usage (Pointer)
            0xA1, 0x00,             //   Collection (Physical)
            0x05, 0x09,             //     Usage Page (Buttons)
            0x19, 0x01, 0x29, 0x03, //     Buttons 1 to 3
            0x15, 0x00, 0x25, 0x01, //     0 or 1
            0x95, 0x03, 0x75, 0x01, //     3 x 1 bit
            0x81, 0x02,             //     Input (Data, Variable, Absolute)
            0x95, 0x01, 0x75, 0x05, //     5 bits of padding
            0x81, 0x03,             //     Input (Constant)
            0x05, 0x01,             //     Usage Page (Generic Desktop)
            0x09, 0x30, 0x09, 0x31, //     X, Y
            0x16, 0x01, 0x80,       //     -32767
            0x26, 0xFF, 0x7F,       //     to 32767
            0x95, 0x02, 0x75, 0x10, //     2 x 16 bits
            0x81, 0x06,             //     Input (Data, Variable, Relative)
            0x09, 0x38,             //     Wheel
            0x15, 0x81, 0x25, 0x7F, //     -127 to 127
            0x95, 0x01, 0x75, 0x08, //     1 x 8 bits
            0x81, 0x06,             //     Input (Data, Variable, Relative)
            0x05, 0x0C,             //     Usage Page (Consumer)
            0x0A, 0x38, 0x02,       //     AC Pan (sideways wheel)
            0x95, 0x01, 0x75, 0x08, //     1 x 8 bits
            0x81, 0x06,             //     Input (Data, Variable, Relative)
            0xC0, 0xC0,             // End Collections
    };

    private final RandomAccessFile device;
    private boolean old;
    private int buttons;

    UhidMouse() throws Exception {
        device = new RandomAccessFile("/dev/uhid", "rw");
        try {
            old = !create();
            ignoreAnswers();
            waitUntilAndroidSeesIt();
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    /** Returns false if the kernel only understood the old message. */
    private boolean create() throws Exception {
        byte[] descriptor = new byte[DESCRIPTOR.length];
        for (int i = 0; i < descriptor.length; i++) descriptor[i] = (byte) DESCRIPTOR[i];
        byte[] name = new byte[128 + 64 + 64]; // name, phys, uniq
        byte[] text = NAME.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(text, 0, name, 0, text.length);

        ByteBuffer message = message(4 + 256 + 20 + 4096, CREATE).put(name)
                .putShort((short) descriptor.length).putShort((short) BUS_USB)
                .putInt(VENDOR).putInt(PRODUCT).putInt(0).putInt(0)
                .put(descriptor);
        try {
            device.write(message.array());
            return true;
        } catch (IOException e) {
            createOld(name, descriptor);
            return false;
        }
    }

    /** The old message holds the address of the descriptor instead of the descriptor itself. */
    private void createOld(byte[] name, byte[] descriptor) throws Exception {
        ByteBuffer memory = ByteBuffer.allocateDirect(descriptor.length);
        memory.put(descriptor);
        Field address = Buffer.class.getDeclaredField("address");
        address.setAccessible(true);
        long pointer = address.getLong(memory);

        ByteBuffer message = message(4 + 256 + 8 + 20, OLD_CREATE).put(name);
        if (Process.is64Bit()) message.putLong(pointer); else message.putInt((int) pointer);
        message.putShort((short) descriptor.length).putShort((short) BUS_USB)
                .putInt(VENDOR).putInt(PRODUCT).putInt(0).putInt(0);
        device.write(message.array());
        memory.clear(); // Keeps the memory alive until the kernel has read it.
    }

    private static ByteBuffer message(int size, int type) {
        return ByteBuffer.allocate(size).order(ByteOrder.nativeOrder()).putInt(type);
    }

    /** The kernel reports when the mouse is opened or closed. Nobody needs it, so read it away. */
    private void ignoreAnswers() throws IOException {
        final FileInputStream answers = new FileInputStream(device.getFD());
        Thread thread = new Thread() {
            @Override
            public void run() {
                byte[] buffer = new byte[4400];
                try {
                    while (answers.read(buffer) >= 0) {
                        // Ignored.
                    }
                } catch (IOException ignored) {
                    // Closed.
                }
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private static void waitUntilAndroidSeesIt() throws Exception {
        long deadline = SystemClock.uptimeMillis() + START_TIMEOUT_MS;
        while (true) {
            InputDevice found = Framework.findInputDevice(NAME);
            if (found != null) {
                if ((found.getSources() & InputDevice.SOURCE_MOUSE) != InputDevice.SOURCE_MOUSE) {
                    throw new IOException("the box doesn't treat it as a mouse");
                }
                SystemClock.sleep(200); // Events sent before the box starts reading are lost.
                return;
            }
            if (SystemClock.uptimeMillis() > deadline) throw new IOException("no mouse appeared");
            SystemClock.sleep(50);
        }
    }

    @Override
    public void move(int x, int y) throws IOException {
        send(x, y, 0, 0);
    }

    @Override
    public void button(boolean down) throws IOException {
        buttons = down ? 1 : 0;
        send(0, 0, 0, 0);
    }

    @Override
    public void scroll(int vertical, int horizontal) throws IOException {
        send(0, 0, vertical, horizontal);
    }

    private synchronized void send(int x, int y, int wheel, int pan) throws IOException {
        ByteBuffer report = ByteBuffer.allocate(REPORT_SIZE).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) buttons)
                .putShort((short) limit(x, 32767)).putShort((short) limit(y, 32767))
                .put((byte) limit(wheel, 127)).put((byte) limit(pan, 127));
        ByteBuffer message;
        if (old) {
            message = message(4 + OLD_INPUT_DATA + 2, OLD_INPUT).put(report.array());
            message.position(4 + OLD_INPUT_DATA);
            message.putShort((short) REPORT_SIZE);
        } else {
            message = message(4 + 2 + REPORT_SIZE, INPUT)
                    .putShort((short) REPORT_SIZE).put(report.array());
        }
        device.write(message.array());
    }

    private static int limit(int value, int max) {
        return Math.max(-max, Math.min(max, value));
    }

    @Override
    public void close() throws IOException {
        try {
            device.write(message(4, DESTROY).array());
        } finally {
            device.close();
        }
    }
}
