package com.shizuku.nettvremote.helper;

import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs on the TV box as the adb user and stays alive for the whole connection. Android's own
 * "input keyevent" command starts a new Java process per key press, which takes around a second
 * on these boxes; this keeps one process running so key presses are immediate.
 *
 * Reads one command per line on stdin: "NUMBER COMMAND ARGUMENTS". It answers with zero or more
 * lines "NUMBER DATA" followed by "NUMBER ok" or "NUMBER err MESSAGE". Commands numbered 0 get no
 * answer, so that pointer movement never has to wait.
 */
public final class Main {
    /** The phone says something at least every 20 seconds. Silence means it is gone. */
    private static final long SILENCE_MS = 75_000;

    private static PrintStream out;
    private static final Pointer pointer = new Pointer();
    private static volatile long lastHeard = SystemClock.elapsedRealtime();

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        out = new PrintStream(System.out, true, "UTF-8");
        // Anything the framework prints must not end up in the middle of an answer.
        System.setOut(System.err);
        try {
            Looper.prepareMainLooper();
            Framework.initInput();
        } catch (Throwable t) {
            out.println("err " + describe(t));
            return;
        }
        out.println("ready");
        exitWhenForgotten();

        // Reading apps or starting the mouse takes a while and must not hold up key presses.
        final ExecutorService slow = Executors.newSingleThreadExecutor();
        slow.execute(new Runnable() {
            @Override
            public void run() {
                Looper.prepare(); // Android's own classes expect one, though nothing uses it.
            }
        });
        BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            lastHeard = SystemClock.elapsedRealtime();
            String[] parts = line.split(" ", 3);
            if (parts.length < 2) continue;
            final String id = parts[0];
            final String command = parts[1];
            final String argument = parts.length > 2 ? parts[2] : "";
            if (command.equals("apps") || command.equals("icon") || command.equals("mouse")) {
                slow.execute(new Runnable() {
                    @Override
                    public void run() {
                        handle(id, command, argument);
                    }
                });
            } else {
                handle(id, command, argument);
            }
        }
        exit();
    }

    private static void handle(String id, String command, String argument) {
        String result;
        try {
            run(id, command, argument);
            result = "ok";
        } catch (Throwable t) {
            result = "err " + describe(t);
        }
        if (!id.equals("0")) out.println(id + " " + result);
    }

    private static void run(String id, String command, String argument) throws Exception {
        String[] args = argument.split(" ");
        switch (command) {
            case "ping":
                break;
            case "key":
                Keys.press(Integer.parseInt(args[0]), args.length > 1);
                break;
            case "edit": // BACKSPACES [TEXT]
                for (int i = Integer.parseInt(args[0]); i > 0; i--) {
                    Keys.press(android.view.KeyEvent.KEYCODE_DEL, false);
                }
                if (args.length > 1) Keys.type(decode(args[1]));
                break;
            case "paste":
                Clipboard.paste(decode(argument));
                break;
            case "apps":
                Apps.list(id, out);
                break;
            case "icon":
                Apps.icon(id, argument, out);
                break;
            case "mouse": // [METHOD]: answers with the method that works
                out.println(id + " " + pointer.start(argument));
                break;
            case "m":
                pointer.move(Integer.parseInt(args[0]), Integer.parseInt(args[1]));
                break;
            case "b":
                pointer.button(args[0].equals("1"));
                break;
            case "w":
                pointer.scroll(Integer.parseInt(args[0]), Integer.parseInt(args[1]));
                break;
            default:
                throw new IllegalArgumentException("unknown command");
        }
    }

    private static String decode(String base64) {
        return new String(Base64.decode(base64, Base64.NO_WRAP), StandardCharsets.UTF_8);
    }

    /** If the phone vanished without saying goodbye, don't stay behind on the box. */
    private static void exitWhenForgotten() {
        Thread thread = new Thread() {
            @Override
            public void run() {
                while (SystemClock.elapsedRealtime() - lastHeard < SILENCE_MS) {
                    SystemClock.sleep(5_000);
                }
                exit();
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private static void exit() {
        pointer.close();
        System.exit(0);
    }

    static String describe(Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        return (cause.getClass().getSimpleName() + ": " + cause.getMessage()).replace('\n', ' ');
    }
}
