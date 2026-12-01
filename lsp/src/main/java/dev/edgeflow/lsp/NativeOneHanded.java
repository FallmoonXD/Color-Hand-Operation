package dev.edgeflow.lsp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import java.lang.reflect.Method;

/** The vendor status bar's enter-only request on the verified PKR110 firmware. */
final class NativeOneHanded {
    private final Object statusBar;
    private final Method control;
    private final int start;

    private NativeOneHanded(Object statusBar, Method control, int start) {
        this.statusBar = statusBar;
        this.control = control;
        this.start = start;
    }

    static NativeOneHanded resolve(Context context) {
        if (!BackendIdentity.PKR110_BUILD.equals(Build.FINGERPRINT)
                || context.checkSelfPermission("oplus.permission.OPLUS_COMPONENT_SAFE") != PackageManager.PERMISSION_GRANTED)
            return null;
        try {
            Class<?> type = Class.forName("android.app.OplusStatusBarManager");
            Method control = type.getMethod("controlOneHandedMode", int.class, String.class);
            if (control.getReturnType() != boolean.class) return null;
            int start = type.getField("CMD_START_ONE_HANDED_MODE").getInt(null);
            return new NativeOneHanded(type.getConstructor().newInstance(), control, start);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** A null result means the request was submitted. The system owns the transition. */
    String enter(Context context) {
        try {
            if (!NativeInputApi.isInteractiveOwner(context)) return "请在主用户解锁后使用单手模式";
            if (Settings.Secure.getInt(context.getContentResolver(), "one_handed_mode_enabled", 0) != 1)
                return "请先在系统设置中开启单手模式";
            if (context.getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT)
                return "请在竖屏下使用单手模式";
            return Boolean.TRUE.equals(control.invoke(statusBar, start, context.getPackageName()))
                    ? null : "系统未接受单手模式请求";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            Log.w("CHOOneHanded", "System one-handed mode unavailable", unavailable);
            return "系统单手模式暂不可用";
        }
    }
}
