package dev.edgeflow.lsp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import android.view.Display;
import android.view.inputmethod.InputMethodManager;
import java.lang.reflect.Method;

/** The default-display picker used by the navigation bar on the verified firmware. */
final class NativeImePicker {
    private final InputMethodManager manager;
    private final Method showPicker;

    private NativeImePicker(InputMethodManager manager, Method showPicker) {
        this.manager = manager;
        this.showPicker = showPicker;
    }

    static NativeImePicker resolve(Context context) {
        if (!BackendIdentity.PKR110_BUILD.equals(Build.FINGERPRINT)
                || context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission("android.permission.INTERACT_ACROSS_USERS_FULL") != PackageManager.PERMISSION_GRANTED)
            return null;
        try {
            InputMethodManager manager = context.getSystemService(InputMethodManager.class);
            Method method = InputMethodManager.class.getMethod("showInputMethodPickerFromSystem", boolean.class, int.class, int.class);
            return manager != null && method.getReturnType() == void.class ? new NativeImePicker(manager, method) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    boolean show(Context context) {
        try {
            if (!NativeInputApi.isInteractiveOwner(context)) return false;
            // Include auxiliary subtypes, using the navigation bar's default entry point.
            showPicker.invoke(manager, true, 0, Display.DEFAULT_DISPLAY);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            Log.w("CHOImePicker", "System input method picker unavailable", unavailable);
            return false;
        }
    }
}
