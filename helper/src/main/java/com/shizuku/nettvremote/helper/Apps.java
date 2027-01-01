package com.shizuku.nettvremote.helper;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

final class Apps {
    private static final int ICON_SIZE = 128;

    private Apps() {
    }

    /** One line per launchable app: "COMPONENT BASE64(LABEL)". */
    static void list(String id, PrintStream out) throws Exception {
        PackageManager pm = Framework.context().getPackageManager();
        Map<String, ResolveInfo> byPackage = new LinkedHashMap<>();
        // TV launcher entries first, so an app offering both opens its TV screen.
        String[] categories = {"android.intent.category.LEANBACK_LAUNCHER", Intent.CATEGORY_LAUNCHER};
        for (String category : categories) {
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo info : pm.queryIntentActivities(intent, 0)) {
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
            out.println(id + " " + info.activityInfo.packageName + "/" + info.activityInfo.name + " "
                    + Base64.encodeToString(label.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        }
    }

    /** One line: BASE64(PNG). */
    static void icon(String id, String packageName, PrintStream out) throws Exception {
        Drawable icon = Framework.context().getPackageManager().getApplicationIcon(packageName);
        Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
        icon.draw(new Canvas(bitmap));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, png);
        out.println(id + " " + Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP));
    }
}
