package com.shizuku.nettvremote.helper;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs on the TV box as the adb "shell" user and stays alive for the whole connection. Android's
 * own "input keyevent" command starts a new Java process per key press, which takes around a
 * second on these boxes; this keeps one process running so key presses are immediate.
 *
 * Reads one command per line on stdin and answers with zero or more data lines followed by
 * "ok" or "err MESSAGE". It exits when the connection closes.
 */
public final class Main {
    private static final int ICON_SIZE = 96;

    private static Object inputManager;
    private static Method injectInputEvent;
    private static Context context;

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        // Anything the framework prints must not end up in the middle of an answer.
        System.setOut(System.err);
        try {
            Looper.prepareMainLooper();
            initInput();
        } catch (Throwable t) {
            out.println("err " + describe(t));
            return;
        }
        out.println("ready");

        BufferedReader in = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            try {
                handle(line, out);
                out.println("ok");
            } catch (Throwable t) {
                out.println("err " + describe(t));
            }
        }
        System.exit(0);
    }

    private static void handle(String line, PrintStream out) throws Exception {
        int space = line.indexOf(' ');
        String command = space < 0 ? line : line.substring(0, space);
        String argument = space < 0 ? "" : line.substring(space + 1);
        switch (command) {
            case "ping":
                break;
            case "key":
                pressKey(Integer.parseInt(argument));
                break;
            case "text":
                typeText(new String(Base64.decode(argument, Base64.NO_WRAP),
                        StandardCharsets.UTF_8));
                break;
            case "apps":
                listApps(out);
                break;
            case "icon":
                writeIcon(argument, out);
                break;
            default:
                throw new IllegalArgumentException("unknown command");
        }
    }

    // ---- Key presses ----

    private static void initInput() throws Exception {
        Class<?> managerClass;
        try {
            managerClass = Class.forName("android.hardware.input.InputManagerGlobal"); // Android 14+
        } catch (ClassNotFoundException e) {
            managerClass = Class.forName("android.hardware.input.InputManager");
        }
        inputManager = managerClass.getDeclaredMethod("getInstance").invoke(null);
        injectInputEvent = managerClass.getMethod(
                "injectInputEvent", InputEvent.class, int.class);
    }

    private static void pressKey(int keyCode) throws Exception {
        long now = SystemClock.uptimeMillis();
        inject(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD));
        inject(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD));
    }

    private static void typeText(String text) throws Exception {
        KeyCharacterMap map = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD);
        KeyEvent[] events = map.getEvents(text.toCharArray());
        if (events == null) {
            throw new IllegalArgumentException("unsupported characters");
        }
        for (KeyEvent event : events) {
            inject(KeyEvent.changeTimeRepeat(event, SystemClock.uptimeMillis(), 0));
        }
    }

    private static void inject(InputEvent event) throws Exception {
        // Mode 0 = don't wait for the app on screen to finish handling it.
        if (!(Boolean) injectInputEvent.invoke(inputManager, event, 0)) {
            throw new IllegalStateException("key press was refused");
        }
    }

    // ---- Installed apps ----

    /** One line per launchable app: "app COMPONENT BASE64(LABEL)". */
    private static void listApps(PrintStream out) throws Exception {
        PackageManager pm = context().getPackageManager();
        Map<String, ResolveInfo> byPackage = new LinkedHashMap<>();
        // TV launcher entries first, so an app offering both opens its TV screen.
        String[] categories = {"android.intent.category.LEANBACK_LAUNCHER", Intent.CATEGORY_LAUNCHER};
        for (String category : categories) {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
            List<ResolveInfo> found = pm.queryIntentActivities(intent, 0);
            for (ResolveInfo info : found) {
                if (!byPackage.containsKey(info.activityInfo.packageName)) {
                    byPackage.put(info.activityInfo.packageName, info);
                }
            }
        }
        for (ResolveInfo info : byPackage.values()) {
            String label;
            try {
                label = String.valueOf(info.activityInfo.applicationInfo.loadLabel(pm));
            } catch (Throwable t) {
                label = info.activityInfo.packageName;
            }
            out.println("app " + info.activityInfo.packageName + "/" + info.activityInfo.name + " "
                    + Base64.encodeToString(label.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        }
    }

    /** One line: "icon BASE64(PNG)". */
    private static void writeIcon(String packageName, PrintStream out) throws Exception {
        Drawable icon = context().getPackageManager().getApplicationIcon(packageName);
        Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
        icon.draw(new Canvas(bitmap));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, png);
        out.println("icon " + Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP));
    }

    /** A plain app_process program has no Context, so build the system one the framework uses. */
    private static Context context() throws Exception {
        if (context == null) {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Constructor<?> constructor = threadClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object thread = constructor.newInstance();
            Field current = threadClass.getDeclaredField("sCurrentActivityThread");
            current.setAccessible(true);
            current.set(null, thread);
            context = (Context) threadClass.getDeclaredMethod("getSystemContext").invoke(thread);
        }
        return context;
    }

    private static String describe(Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        return (cause.getClass().getSimpleName() + ": " + cause.getMessage()).replace('\n', ' ');
    }
}
