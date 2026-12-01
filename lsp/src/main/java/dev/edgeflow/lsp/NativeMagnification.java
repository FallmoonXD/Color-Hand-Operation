package dev.edgeflow.lsp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.accessibility.AccessibilityManager;
import java.lang.reflect.Method;
import java.util.List;

/** Enter the user's configured fullscreen magnification through the stock SystemUI operation. */
final class NativeMagnification {
    private static final String TARGET = "com.android.server.accessibility.MagnificationController";
    private final AccessibilityManager manager;
    private final Method targets, zoomIn;
    private final int shortcutTypes;

    private NativeMagnification(AccessibilityManager manager) throws ReflectiveOperationException {
        this.manager = manager;
        targets = AccessibilityManager.class.getMethod("getAccessibilityShortcutTargets", int.class, int.class);
        zoomIn = AccessibilityManager.class.getMethod("enableMagnificationAndZoomIn", int.class);
        shortcutTypes = Class.forName("com.android.internal.accessibility.common.ShortcutConstants$UserShortcutType")
                .getField("ALL").getInt(null);
        if (targets.getReturnType() != List.class || zoomIn.getReturnType() != void.class || shortcutTypes == 0)
            throw new NoSuchMethodException("Unexpected magnification interface");
    }

    static NativeMagnification resolve(Context context) {
        if (!BackendIdentity.PKR110_BUILD.equals(Build.FINGERPRINT)
                || context.checkSelfPermission("android.permission.MANAGE_ACCESSIBILITY") != PackageManager.PERMISSION_GRANTED)
            return null;
        try {
            AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
            return manager == null ? null : new NativeMagnification(manager);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** A null result means a request was submitted. The platform owns activation, scale and center. */
    String enter(Context context) {
        try {
            if (!NativeInputApi.isInteractiveOwner(context))
                return "请在主用户解锁后使用屏幕放大";
            if (!(targets.invoke(manager, shortcutTypes, 0) instanceof List<?> enabled) || !enabled.contains(TARGET))
                return "请在系统「内容放大」中打开快捷启用";
            int capability = Settings.Secure.getInt(context.getContentResolver(), "accessibility_magnification_capability", 1);
            int mode = Settings.Secure.getInt(context.getContentResolver(), "accessibility_magnification_mode", 1);
            if ((capability & 1) == 0 || mode != 1)
                return "请在系统「内容放大」中选择全屏放大";
            // This firmware leaves an active session alone and reads the saved scale when starting one.
            zoomIn.invoke(manager, Display.DEFAULT_DISPLAY);
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            Log.w("CHOMagnification", "System magnification unavailable", failure);
            return "系统屏幕放大暂不可用";
        }
    }
}
