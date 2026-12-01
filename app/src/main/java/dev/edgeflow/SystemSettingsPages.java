package dev.edgeflow;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.util.Log;

/** User-facing settings activities shared by edge gestures and the app's tool windows. */
public final class SystemSettingsPages {
    public static boolean open(Context context, String id) {
        try {
            return switch (id) {
                case "settings" -> start(context, new Intent(Settings.ACTION_SETTINGS));
                case "accessibility_settings" -> start(context, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                case "hotspot_settings" ->
                        start(context, new Intent("android.settings.OPLUS_WIFI_AP_SETTINGS").setPackage("com.oplus.wirelesssettings"))
                                || start(context, new Intent("android.settings.TETHER_SETTINGS"));
                case "eye_comfort_settings" ->
                        start(context, new Intent(Settings.ACTION_NIGHT_DISPLAY_SETTINGS))
                                || start(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS)
                                        .putExtra(":settings:fragment_args_key", "night_display_activated"));
                default -> false;
            };
        } catch (RuntimeException unavailable) {
            Log.w("CHOSettings", "Settings page unavailable: " + id, unavailable);
            return false;
        }
    }

    private static boolean start(Context context, Intent intent) {
        int flags = PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY;
        for (ResolveInfo match : context.getPackageManager().queryIntentActivities(intent, flags)) {
            ActivityInfo activity = match.activityInfo;
            if (activity == null || !activity.exported) continue;
            Intent launch = new Intent(intent).setClassName(activity.packageName, activity.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(launch);
                return true;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // A settings component may have been disabled or may require a vendor permission.
            }
        }
        return false;
    }

    private SystemSettingsPages() {}
}
