package io.github.adekbat307.rigcore.gamespace;

import io.github.adekbat307.rigcore.hardware.HardwareModels;

import java.util.Locale;

public final class GameSessionManager {

    public static final long EXIT_GRACE_MS = 1500L;
    public static final int BYPASS_ENGAGE_MIN_PCT = 20;
    public static final int BYPASS_RELEASE_MIN_PCT = 15;

    public interface Hooks {
        GameModels.GameProfile findProfile(String pkg);
        GameModels.NormalStateSnapshot captureNormalSnapshot();
        void pauseHyperCool();
        void resumeHyperCool();
        void applyGameProfile(GameModels.GameProfile profile);
        void restoreNormalSnapshot(GameModels.NormalStateSnapshot snapshot);
        void setHudActive(boolean active);
        void setDrawerVisible(boolean visible, GameModels.GameProfile profile);
        void setBypassCharging(boolean enabled);
    }

    private final Hooks hooks;

    private GameModels.GameProfile activeGame;
    private GameModels.NormalStateSnapshot normalSnapshot;
    private boolean hyperCoolPausedInSession = false;
    private boolean bypassCurrentlyActive = false;
    private boolean bypassManualOverride = false;
    private boolean hudAutoEnabledByGame = false;
    private long exitPendingSinceMs = -1L;

    public GameSessionManager(Hooks hooks) {
        this.hooks = hooks;
    }

    public static boolean isIgnoredOverlayOrSystemPackage(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) {
            return true;
        }
        String lower = pkg.toLowerCase(Locale.US);
        return lower.equals("com.android.systemui")
                || lower.equals("miui.systemui.plugin")
                || lower.equals("io.github.adekbat307.rigcore")
                || lower.equals("android")
                || lower.contains("inputmethod")
                || lower.contains("keyboard")
                || lower.contains("gboard")
                || lower.contains("permissioncontroller");
    }

    public static GameModels.BypassAction evaluateBypassCharging(
            boolean profileWantsBypass,
            boolean isCharging,
            int batteryPct,
            boolean currentlyBypassed) {
        if (!profileWantsBypass || !isCharging) {
            return currentlyBypassed ? GameModels.BypassAction.DISABLE : GameModels.BypassAction.KEEP;
        }
        if (currentlyBypassed) {
            if (batteryPct > 0 && batteryPct < BYPASS_RELEASE_MIN_PCT) {
                return GameModels.BypassAction.DISABLE;
            }
            return GameModels.BypassAction.KEEP;
        }
        if (batteryPct >= BYPASS_ENGAGE_MIN_PCT) {
            return GameModels.BypassAction.ENABLE;
        }
        return GameModels.BypassAction.KEEP;
    }

    public synchronized GameModels.GameProfile getActiveGame() {
        return activeGame;
    }

    public synchronized void onForegroundPackage(String pkg, long nowMs) {
        if (isIgnoredOverlayOrSystemPackage(pkg)) {
            return;
        }

        if (activeGame != null && activeGame.packageName.equals(pkg)) {
            exitPendingSinceMs = -1L;
            return;
        }

        GameModels.GameProfile target = hooks.findProfile(pkg);
        if (target != null) {
            if (activeGame != null) {
                finishSessionLocked();
            }
            startSessionLocked(target);
            return;
        }

        if (activeGame != null && exitPendingSinceMs < 0L) {
            exitPendingSinceMs = nowMs;
        }
    }

    public synchronized void onTick(long nowMs, HardwareModels.BatteryThermalStatus battery) {
        if (activeGame == null) {
            return;
        }
        if (exitPendingSinceMs >= 0L && (nowMs - exitPendingSinceMs) >= EXIT_GRACE_MS) {
            finishSessionLocked();
            return;
        }
        if (battery != null) {
            boolean wantsBypass = activeGame.bypassCharging || bypassManualOverride;
            GameModels.BypassAction action = evaluateBypassCharging(
                    wantsBypass,
                    battery.pluggedIn,
                    battery.levelPct,
                    bypassCurrentlyActive
            );
            if (action == GameModels.BypassAction.ENABLE) {
                bypassCurrentlyActive = true;
                hooks.setBypassCharging(true);
            } else if (action == GameModels.BypassAction.DISABLE) {
                bypassCurrentlyActive = false;
                bypassManualOverride = false;
                hooks.setBypassCharging(false);
            }
        }
    }

    public synchronized boolean toggleManualBypassCharging(HardwareModels.BatteryThermalStatus battery) {
        if (bypassCurrentlyActive) {
            bypassCurrentlyActive = false;
            bypassManualOverride = false;
            hooks.setBypassCharging(false);
            return false;
        }
        if (battery == null || !battery.pluggedIn || battery.levelPct < BYPASS_ENGAGE_MIN_PCT) {
            return false;
        }
        bypassManualOverride = true;
        bypassCurrentlyActive = true;
        hooks.setBypassCharging(true);
        return true;
    }

    public synchronized void forceExitAll() {
        if (activeGame != null) {
            finishSessionLocked();
        } else if (bypassCurrentlyActive) {
            bypassCurrentlyActive = false;
            hooks.setBypassCharging(false);
        }
    }

    private void startSessionLocked(GameModels.GameProfile profile) {
        normalSnapshot = hooks.captureNormalSnapshot();
        activeGame = profile;
        exitPendingSinceMs = -1L;

        if (profile.pauseHyperCool) {
            hooks.pauseHyperCool();
            hyperCoolPausedInSession = true;
        }
        hooks.applyGameProfile(profile);

        if (profile.autoHud && (normalSnapshot == null || !normalSnapshot.hudWasManuallyEnabled)) {
            hudAutoEnabledByGame = true;
            hooks.setHudActive(true);
        } else {
            hudAutoEnabledByGame = false;
        }
        hooks.setDrawerVisible(true, profile);
    }

    private void finishSessionLocked() {
        if (bypassCurrentlyActive || bypassManualOverride || (activeGame != null && activeGame.bypassCharging)) {
            bypassCurrentlyActive = false;
            bypassManualOverride = false;
            hooks.setBypassCharging(false);
        }
        hooks.setDrawerVisible(false, activeGame);
        if (hudAutoEnabledByGame) {
            hudAutoEnabledByGame = false;
            hooks.setHudActive(false);
        }
        if (normalSnapshot != null) {
            hooks.restoreNormalSnapshot(normalSnapshot);
            normalSnapshot = null;
        }
        if (hyperCoolPausedInSession) {
            hyperCoolPausedInSession = false;
            hooks.resumeHyperCool();
        }
        activeGame = null;
        exitPendingSinceMs = -1L;
    }
}
