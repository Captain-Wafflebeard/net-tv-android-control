package com.shizuku.nettvremote.helper;

import android.content.Context;
import android.os.IBinder;
import android.os.Process;
import android.view.InputDevice;
import android.view.InputEvent;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** The hidden parts of Android the helper needs, which only the adb user may use. */
final class Framework {
    private static Object inputManager;
    private static Method injectInputEvent;
    private static Context context;

    private Framework() {
    }

    static void initInput() throws Exception {
        Class<?> managerClass;
        try {
            managerClass = Class.forName("android.hardware.input.InputManagerGlobal"); // Android 14+
        } catch (ClassNotFoundException e) {
            managerClass = Class.forName("android.hardware.input.InputManager");
        }
        inputManager = managerClass.getDeclaredMethod("getInstance").invoke(null);
        injectInputEvent = managerClass.getMethod("injectInputEvent", InputEvent.class, int.class);
    }

    static void inject(InputEvent event) throws Exception {
        // Mode 0 = don't wait for the app on screen to finish handling it.
        if (!(Boolean) injectInputEvent.invoke(inputManager, event, 0)) {
            throw new IllegalStateException("input was refused");
        }
    }

    /** Asks the system itself each time, because InputManager's own list may be out of date. */
    static InputDevice findInputDevice(String name) throws Exception {
        Object service = service("input", "android.hardware.input.IInputManager");
        Method getDevice = service.getClass().getMethod("getInputDevice", int.class);
        for (int id : (int[]) service.getClass().getMethod("getInputDeviceIds").invoke(service)) {
            InputDevice device = (InputDevice) getDevice.invoke(service, id);
            if (device != null && name.equals(device.getName())) return device;
        }
        return null;
    }

    static Object service(String name, String interfaceName) throws Exception {
        IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, name);
        return Class.forName(interfaceName + "$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    /** The package this process may act as: adb's own, or the system's when adb runs as root. */
    static String callingPackage() {
        return Process.myUid() == 0 ? "android" : "com.android.shell";
    }

    /** A plain app_process program has no Context, so build the system one the framework uses. */
    static synchronized Context context() throws Exception {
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
}
