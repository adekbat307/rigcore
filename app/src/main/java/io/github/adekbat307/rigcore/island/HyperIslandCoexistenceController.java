package io.github.adekbat307.rigcore.island;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HyperIslandCoexistenceController {

    public static final long RESTORE_DEBOUNCE_MS = 450L;

    private static final Pattern FRAME_HEIGHT_PATTERN = Pattern.compile(
            "frame=\\[(\\d+),(\\d+)]\\[(\\d+),(\\d+)]");

    private boolean hyperWindowCurrentlyActive = false;
    private long hyperWindowHiddenAtMs = -1L;

    private boolean screenOn = true;
    private boolean keyguardLocked = false;
    private boolean shadeExpanded = false;
    private boolean landscape = false;
    private boolean hideOnLockscreen = false;
    private boolean hideInLandscape = true;

    public static boolean parseDynamicIslandWindowActive(String dumpsysSlice) {
        if (dumpsysSlice == null || dumpsysSlice.trim().isEmpty()) {
            return false;
        }
        if (!dumpsysSlice.contains("DynamicIslandWindow")) {
            return false;
        }
        boolean viewVisible = dumpsysSlice.contains("mViewVisibility=0x0");
        boolean onScreen = dumpsysSlice.contains("isOnScreen=true");
        boolean isVisible = dumpsysSlice.contains("isVisible=true");
        boolean hasSurface = dumpsysSlice.contains("mHasSurface=true");
        boolean nonZeroHeight = false;

        Matcher m = FRAME_HEIGHT_PATTERN.matcher(dumpsysSlice);
        if (m.find()) {
            try {
                int top = Integer.parseInt(m.group(2));
                int bottom = Integer.parseInt(m.group(4));
                nonZeroHeight = (bottom - top) > 4;
            } catch (NumberFormatException ignored) {
                nonZeroHeight = false;
            }
        }

        if (!viewVisible) {
            return false;
        }
        return onScreen || isVisible || (hasSurface && nonZeroHeight);
    }

    public static boolean isHyperOsFocusNotification(Set<String> extraKeys) {
        if (extraKeys == null || extraKeys.isEmpty()) {
            return false;
        }
        for (String key : extraKeys) {
            if (key == null) {
                continue;
            }
            String lower = key.toLowerCase(Locale.US);
            if (lower.startsWith("miui.focus") || lower.contains("miui.island") || lower.contains("hyper.island")) {
                return true;
            }
        }
        return false;
    }

    public void updateHyperIslandWindow(boolean active, long nowMs) {
        if (active) {
            hyperWindowCurrentlyActive = true;
            hyperWindowHiddenAtMs = -1L;
        } else {
            if (hyperWindowCurrentlyActive) {
                hyperWindowCurrentlyActive = false;
                hyperWindowHiddenAtMs = nowMs;
            }
        }
    }

    public void updateEnvironment(
            boolean screenOn,
            boolean keyguardLocked,
            boolean shadeExpanded,
            boolean landscape,
            boolean hideOnLockscreen,
            boolean hideInLandscape) {
        this.screenOn = screenOn;
        this.keyguardLocked = keyguardLocked;
        this.shadeExpanded = shadeExpanded;
        this.landscape = landscape;
        this.hideOnLockscreen = hideOnLockscreen;
        this.hideInLandscape = hideInLandscape;
    }

    public boolean shouldYieldToHyperIsland(IslandModels.HyperMode mode, long nowMs) {
        if (mode != IslandModels.HyperMode.AUTO_YIELD) {
            return false;
        }
        if (hyperWindowCurrentlyActive) {
            return true;
        }
        if (hyperWindowHiddenAtMs >= 0L) {
            long elapsed = nowMs - hyperWindowHiddenAtMs;
            if (elapsed >= 0L && elapsed < RESTORE_DEBOUNCE_MS) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPendingContent(
            IslandModels.IslandInput input,
            IslandModels.HyperMode mode,
            long nowMs) {
        if (!screenOn || shadeExpanded || input == null) {
            return false;
        }
        if (landscape && hideInLandscape) {
            return false;
        }
        if (keyguardLocked && hideOnLockscreen) {
            return false;
        }
        if (input.notif != null && input.notif.isAliveAt(nowMs) && !keyguardLocked) {
            boolean skipForFocus = input.notif.isHyperOsFocus && mode == IslandModels.HyperMode.AUTO_YIELD;
            if (!skipForFocus) return true;
        }
        if (input.chargingBt != null && input.chargingBt.isAliveAt(nowMs)) return true;
        if (input.media != null && input.media.isActive()) return true;
        if (input.timer != null && input.timer.active) return true;
        return input.showIdle;
    }

    public IslandModels.IslandRenderState computeEffectiveState(
            IslandModels.IslandInput input,
            IslandModels.HyperMode mode,
            long nowMs) {
        if (!screenOn || shadeExpanded) {
            return IslandModels.IslandRenderState.hidden(false);
        }
        if (landscape && hideInLandscape) {
            return IslandModels.IslandRenderState.hidden(false);
        }
        if (keyguardLocked && hideOnLockscreen) {
            return IslandModels.IslandRenderState.hidden(false);
        }
        if (shouldYieldToHyperIsland(mode, nowMs)) {
            return IslandModels.IslandRenderState.hidden(true);
        }
        if (input == null) {
            return IslandModels.IslandRenderState.hidden(false);
        }

        IslandModels.NotifInfo effectiveNotif = null;
        if (input.notif != null && input.notif.isAliveAt(nowMs)) {
            boolean skipForFocus = input.notif.isHyperOsFocus && mode == IslandModels.HyperMode.AUTO_YIELD;
            // Lockscreen privacy: never display notification bodies while locked
            if (!skipForFocus && !keyguardLocked) {
                effectiveNotif = input.notif;
            }
        }

        IslandModels.ChargingBtInfo effectiveChg =
                (input.chargingBt != null && input.chargingBt.isAliveAt(nowMs)) ? input.chargingBt : null;
        IslandModels.MediaInfo effectiveMedia =
                (input.media != null && input.media.isActive()) ? input.media : null;
        IslandModels.TimerState effectiveTimer =
                (input.timer != null && input.timer.active) ? input.timer : null;

        if (effectiveNotif != null) {
            return new IslandModels.IslandRenderState(
                    true, false, IslandModels.IslandSlot.NOTIFICATION, false,
                    effectiveMedia, effectiveNotif, effectiveTimer, effectiveChg
            );
        }
        if (effectiveChg != null) {
            return new IslandModels.IslandRenderState(
                    true, false, IslandModels.IslandSlot.CHARGING_BT, false,
                    effectiveMedia, null, effectiveTimer, effectiveChg
            );
        }
        if (effectiveMedia != null) {
            boolean dual = effectiveTimer != null;
            return new IslandModels.IslandRenderState(
                    true, false, IslandModels.IslandSlot.MEDIA, dual,
                    effectiveMedia, null, effectiveTimer, null
            );
        }
        if (effectiveTimer != null) {
            return new IslandModels.IslandRenderState(
                    true, false, IslandModels.IslandSlot.TIMER, false,
                    null, null, effectiveTimer, null
            );
        }
        if (input.showIdle) {
            return new IslandModels.IslandRenderState(
                    true, false, IslandModels.IslandSlot.IDLE, false,
                    null, null, null, null
            );
        }
        return IslandModels.IslandRenderState.hidden(false);
    }
}
