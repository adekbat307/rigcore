package io.github.adekbat307.rigcore.gamespace;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.island.SmartIslandOverlayController;

import java.util.List;

public final class RigCoreAccessibilityService extends AccessibilityService {

    private static volatile RigCoreAccessibilityService instance;

    private AppPrefs prefs;
    private SmartIslandOverlayController islandController;

    public static RigCoreAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public SmartIslandOverlayController getIslandController() {
        return islandController;
    }

    public void reloadIslandSettings() {
        if (islandController != null) {
            islandController.applySettings();
        }
    }

    public void pushTelemetryToIsland(HardwareModels.TelemetrySnapshot snap) {
        if (islandController != null) {
            islandController.updateTelemetry(snap);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        prefs = new AppPrefs(this);
        islandController = new SmartIslandOverlayController(this, prefs, RootShell.getInstance());
        if (prefs.isIslandEnabled()) {
            islandController.attach();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        int type = event.getEventType();
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";

        boolean dynamicIslandVisible = false;
        boolean shadeOpen = false;
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    if (w == null) continue;
                    CharSequence titleCs = w.getTitle();
                    String title = titleCs != null ? titleCs.toString() : "";
                    Rect bounds = new Rect();
                    w.getBoundsInScreen(bounds);
                    if (title.contains("DynamicIslandWindow") && bounds.height() > 4) {
                        dynamicIslandVisible = true;
                    }
                    if (w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM
                            && (w.isActive() || w.isFocused())
                            && bounds.height() > 600
                            && !title.contains("ModalWindowManager")
                            && (title.contains("NotificationShade") || title.contains("Шторка") || title.contains("ControlCenter"))) {
                        shadeOpen = true;
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (islandController != null) {
            islandController.onExternalWindowChanged(pkg, dynamicIslandVisible, shadeOpen);
        }

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !pkg.isEmpty()) {
            CoreForegroundService.dispatchForegroundPackage(pkg);
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanup();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        if (islandController != null) {
            islandController.detach();
            islandController = null;
        }
        if (instance == this) {
            instance = null;
        }
    }
}
