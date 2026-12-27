package io.github.adekbat307.rigcore.core;

import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

import io.github.adekbat307.rigcore.gamespace.RigCoreAccessibilityService;
import io.github.adekbat307.rigcore.island.SmartNotificationListener;

public final class PermissionHelper {

    private PermissionHelper() {
    }

    public static final class Status {
        public final boolean root;
        public final boolean overlay;
        public final boolean accessibility;
        public final boolean notificationListener;
        public final boolean usageStats;
        public final boolean batteryWhitelist;
        public final boolean dndAccess;

        public Status(
                boolean root,
                boolean overlay,
                boolean accessibility,
                boolean notificationListener,
                boolean usageStats,
                boolean batteryWhitelist,
                boolean dndAccess) {
            this.root = root;
            this.overlay = overlay;
            this.accessibility = accessibility;
            this.notificationListener = notificationListener;
            this.usageStats = usageStats;
            this.batteryWhitelist = batteryWhitelist;
            this.dndAccess = dndAccess;
        }
    }

    public static Status inspect(Context ctx, ShellExecutor shell) {
        return new Status(
                shell != null && shell.peekRootAvailable(),
                Settings.canDrawOverlays(ctx),
                isAccessibilityEnabled(ctx),
                isNotificationListenerEnabled(ctx),
                hasUsageStats(ctx),
                isIgnoringBatteryOptimizations(ctx),
                hasDndAccess(ctx)
        );
    }

    public static boolean isAccessibilityEnabled(Context ctx) {
        if (RigCoreAccessibilityService.isRunning()) {
            return true;
        }
        String enabled = Settings.Secure.getString(
                ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null || enabled.isEmpty()) {
            return false;
        }
        String cn = new ComponentName(ctx, RigCoreAccessibilityService.class).flattenToString();
        return enabled.contains(cn) || enabled.contains("RigCoreAccessibilityService");
    }

    public static boolean isNotificationListenerEnabled(Context ctx) {
        String enabled = Settings.Secure.getString(
                ctx.getContentResolver(), "enabled_notification_listeners");
        if (enabled == null || enabled.isEmpty()) {
            return false;
        }
        String cn = new ComponentName(ctx, SmartNotificationListener.class).flattenToString();
        return enabled.contains(cn) || enabled.contains("SmartNotificationListener");
    }

    @SuppressWarnings("deprecation")
    public static boolean hasUsageStats(Context ctx) {
        AppOpsManager aom = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        if (aom == null) return false;
        int mode;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mode = aom.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        } else {
            mode = aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    public static boolean isIgnoringBatteryOptimizations(Context ctx) {
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
    }

    public static boolean hasDndAccess(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    public static boolean ensureAccessibilityEnabledViaRoot(Context ctx, ShellExecutor shell) {
        if (isAccessibilityEnabled(ctx)) {
            return true;
        }
        if (shell == null || !shell.isRootAvailable()) {
            return false;
        }
        String pkg = ctx.getPackageName();
        if (!CommandSanitizer.isValidPackageName(pkg)) {
            return false;
        }
        String accComp = pkg + "/" + RigCoreAccessibilityService.class.getName();
        String nlsComp = pkg + "/" + SmartNotificationListener.class.getName();
        String cmd =
                "cmd notification allow_listener " + nlsComp + " 2>/dev/null; "
                + "cur_acc=$(settings get secure enabled_accessibility_services 2>/dev/null); "
                + "case \"$cur_acc\" in *" + accComp + "*) ;; null|'') settings put secure enabled_accessibility_services \"" + accComp + "\" ;; *) settings put secure enabled_accessibility_services \"$cur_acc:" + accComp + "\" ;; esac; "
                + "settings put secure accessibility_enabled 1 2>/dev/null";
        return shell.exec(cmd, 4000L).isSuccess();
    }

    public static boolean grantAllViaRoot(Context ctx, ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return false;
        }
        String pkg = ctx.getPackageName();
        if (!CommandSanitizer.isValidPackageName(pkg)) {
            return false;
        }
        String accComp = pkg + "/" + RigCoreAccessibilityService.class.getName();
        String nlsComp = pkg + "/" + SmartNotificationListener.class.getName();
        String cmd =
                "rc=0; "
                + "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow 2>/dev/null || rc=1; "
                + "appops set " + pkg + " GET_USAGE_STATS allow 2>/dev/null || rc=1; "
                + "appops set " + pkg + " RUN_IN_BACKGROUND allow 2>/dev/null; "
                + "appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow 2>/dev/null; "
                + "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS 2>/dev/null; "
                + "dumpsys deviceidle whitelist +" + pkg + " 2>/dev/null; "
                + "cmd notification allow_listener " + nlsComp + " 2>/dev/null; "
                + "cur_acc=$(settings get secure enabled_accessibility_services 2>/dev/null); "
                + "case \"$cur_acc\" in *" + accComp + "*) ;; null|'') settings put secure enabled_accessibility_services \"" + accComp + "\" || rc=1 ;; *) settings put secure enabled_accessibility_services \"$cur_acc:" + accComp + "\" || rc=1 ;; esac; "
                + "settings put secure accessibility_enabled 1 2>/dev/null || rc=1; "
                + "exit $rc";
        return shell.exec(cmd, 6000L).isSuccess();
    }

    public static void openOverlaySettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.getPackageName())));
    }

    public static void openAccessibilitySettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    public static void openNotificationListenerSettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    public static void openUsageAccessSettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
    }

    public static void openBatterySettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    public static void openDndSettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
    }

    public static void openHomeLauncherSettings(Context ctx) {
        safeStart(ctx, new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    private static void safeStart(Context ctx, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Exception ignored) {
        }
    }
}
