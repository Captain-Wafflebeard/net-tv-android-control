package com.shizuku.nettvremote.helper;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.view.Surface;

import java.lang.reflect.Method;

/**
 * An arrow drawn on top of everything, for boxes where Android shows no pointer of its own. The
 * adb user may put a layer on the screen, as the "screencap" and "screenrecord" commands do.
 *
 * Uses the calls of Android 5 to 8. Later versions changed them, and there this simply fails.
 */
final class DrawnPointer {
    private static final int HIDDEN = 0x4; // SurfaceControl.HIDDEN
    private static final int ON_TOP = 0x7FFFFFF0;

    private final Class<?> controlClass = Class.forName("android.view.SurfaceControl");
    private final Method open = controlClass.getMethod("openTransaction");
    private final Method close = controlClass.getMethod("closeTransaction");
    private final Method setPosition =
            controlClass.getMethod("setPosition", float.class, float.class);
    private final Object control;

    DrawnPointer(int screenHeight) throws Exception {
        int size = Math.max(24, screenHeight / 22);
        Class<?> sessionClass = Class.forName("android.view.SurfaceSession");
        control = controlClass.getConstructor(sessionClass, String.class, int.class, int.class,
                        int.class, int.class)
                .newInstance(sessionClass.getConstructor().newInstance(), "NETTV Remote pointer",
                        size, size, PixelFormat.TRANSLUCENT, HIDDEN);
        Surface surface = Surface.class.getConstructor().newInstance();
        Surface.class.getMethod("copyFrom", controlClass).invoke(surface, control);
        Canvas canvas = surface.lockCanvas(null);
        draw(canvas, size);
        surface.unlockCanvasAndPost(canvas);
        surface.release();
        open.invoke(null);
        try {
            controlClass.getMethod("setLayer", int.class).invoke(control, ON_TOP);
            controlClass.getMethod("show").invoke(control);
        } finally {
            close.invoke(null);
        }
    }

    private static void draw(Canvas canvas, int size) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        float unit = size / 24f;
        Path arrow = new Path();
        float[] points = {2, 2, 2, 19, 6.5f, 15, 9.5f, 21.5f, 12.5f, 20, 9.7f, 14, 15.5f, 14};
        arrow.moveTo(points[0] * unit, points[1] * unit);
        for (int i = 2; i < points.length; i += 2) {
            arrow.lineTo(points[i] * unit, points[i + 1] * unit);
        }
        arrow.close();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawPath(arrow, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(1.6f * unit);
        paint.setColor(Color.BLACK);
        canvas.drawPath(arrow, paint);
    }

    void moveTo(float x, float y) throws Exception {
        open.invoke(null);
        try {
            setPosition.invoke(control, x, y);
        } finally {
            close.invoke(null);
        }
    }

    void remove() throws Exception {
        controlClass.getMethod("destroy").invoke(control);
    }
}
