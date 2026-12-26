package com.mtkai.nativeui.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.KeyguardManager;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.TextUtils;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mtkai.nativeui.R;
import com.mtkai.nativeui.core.AppPrefs;
import com.mtkai.nativeui.core.ShellExecutor;
import com.mtkai.nativeui.core.ThemeTokens;
import com.mtkai.nativeui.hardware.CpuParser;
import com.mtkai.nativeui.hardware.CpuRepository;
import com.mtkai.nativeui.hardware.HardwareModels;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SmartIslandOverlayController implements SmartIslandBus.Listener {

    private static final long YIELD_ANIM_MS = 140L;
    private static final long HYPER_PROBE_MIN_INTERVAL_MS = 700L;
    private static final String DUMPSYS_HYPER_CMD =
            "dumpsys window windows 2>/dev/null | awk '/DynamicIslandWindow/,/isOnScreen=/'";

    private static final int PILL_BG = 0xFF0A0B0D;
    private static final int PILL_BORDER = 0xFF23272E;
    private static final int TEXT_PRIMARY = 0xFFECEFF2;
    private static final int TEXT_SECONDARY = 0xFF8B949E;
    private static final int ACCENT = 0xFFE09638;

    private final Context ctx;
    private final AppPrefs prefs;
    private final ShellExecutor shell;
    private final WindowManager wm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();

    private LinearLayout rootContainer;
    private LinearLayout compactRow;
    private TextView leftLabel;
    private TextView rightBadge;
    private LinearLayout expandedBox;
    private WindowManager.LayoutParams layoutParams;

    private boolean attached = false;
    private boolean expanded = false;
    private boolean quickPanelMode = false;
    private boolean currentlyShown = false;
    private boolean lastShadeOpen = false;
    private long lastHyperProbeMs = 0L;
    private volatile HardwareModels.TelemetrySnapshot latestTelemetry;

    private final Runnable yieldProbeRunnable = () -> {
        if (!attached) return;
        triggerThrottledHyperProbe();
        refreshRenderState();
    };

    // Built-in timer / stopwatch state
    private boolean timerRunning = false;
    private boolean timerIsStopwatch = false;
    private long timerTargetEpochMs = 0L;
    private long stopwatchStartEpochMs = 0L;
    private long lastChargingPlugState = -1L;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!attached) {
                return;
            }
            updateTimerTick();
            refreshRenderState();
            if (timerRunning || currentlyShown) {
                mainHandler.postDelayed(this, 500L);
            }
        }
    };

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)
                    || Intent.ACTION_SCREEN_ON.equals(action)
                    || Intent.ACTION_USER_PRESENT.equals(action)) {
                syncEnvironmentFromSystem(lastShadeOpen);
                refreshRenderState();
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(action) && prefs.isIslandChargingEnabled()) {
                int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
                int scale = Math.max(1, intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                int pct = Math.round(level * 100f / scale);
                if (lastChargingPlugState != -1L && lastChargingPlugState != plugged) {
                    long now = System.currentTimeMillis();
                    String title = plugged != 0 ? "Зарядка подключена" : "Отключено от сети";
                    String detail = pct + "%";
                    HardwareModels.TelemetrySnapshot snap = latestTelemetry;
                    if (snap != null && Math.abs(snap.battery.watts) > 0.2f) {
                        detail = String.format(Locale.US, "%+.1f W · %d%%", snap.battery.watts, pct);
                    }
                    SmartIslandBus.getInstance().postChargingBt(
                            new IslandModels.ChargingBtInfo(title, detail, now, now + 3000L)
                    );
                }
                lastChargingPlugState = plugged;
            } else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action) && prefs.isIslandChargingEnabled()) {
                long now = System.currentTimeMillis();
                SmartIslandBus.getInstance().postChargingBt(
                        new IslandModels.ChargingBtInfo("Bluetooth", "Устройство подключено", now, now + 3000L)
                );
            }
        }
    };

    public SmartIslandOverlayController(Context accessibilityCtx, AppPrefs prefs, ShellExecutor shell) {
        this.ctx = accessibilityCtx;
        this.prefs = prefs;
        this.shell = shell;
        this.wm = (WindowManager) accessibilityCtx.getSystemService(Context.WINDOW_SERVICE);
    }

    public void attach() {
        mainHandler.post(() -> {
            if (attached || wm == null || !prefs.isIslandEnabled()) {
                return;
            }
            buildViews();
            layoutParams = createWindowParams();
            try {
                wm.addView(rootContainer, layoutParams);
                attached = true;
            } catch (Exception ignored) {
                attached = false;
                return;
            }

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_BATTERY_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            try {
                ctx.registerReceiver(systemReceiver, filter);
            } catch (Exception ignored) {
            }

            SmartIslandBus.getInstance().addListener(this);
            applyHyperSuppressionIfNeeded();
            syncEnvironmentFromSystem(false);
            refreshRenderState();
        });
    }

    public void detach() {
        mainHandler.post(() -> {
            if (!attached) {
                return;
            }
            mainHandler.removeCallbacks(tickRunnable);
            mainHandler.removeCallbacks(yieldProbeRunnable);
            SmartIslandBus.getInstance().removeListener(this);
            try {
                ctx.unregisterReceiver(systemReceiver);
            } catch (Exception ignored) {
            }
            restoreHyperSuppressionIfSaved();
            try {
                if (rootContainer != null && wm != null) {
                    wm.removeViewImmediate(rootContainer);
                }
            } catch (Exception ignored) {
            }
            attached = false;
            currentlyShown = false;
            expanded = false;
            quickPanelMode = false;
        });
    }

    public void applySettings() {
        mainHandler.post(() -> {
            if (!prefs.isIslandEnabled()) {
                detach();
                return;
            }
            if (!attached) {
                attach();
                return;
            }
            applyHyperSuppressionIfNeeded();
            syncEnvironmentFromSystem(lastShadeOpen);
            updateWindowPositionAndStyle();
            refreshRenderState();
        });
    }

    public void updateTelemetry(HardwareModels.TelemetrySnapshot snap) {
        this.latestTelemetry = snap;
        if (attached && quickPanelMode && expanded) {
            mainHandler.post(this::rebuildQuickPanelContent);
        }
    }

    public void onExternalWindowChanged(String pkg, boolean dynamicIslandVisible, boolean shadeOpen) {
        long now = System.currentTimeMillis();
        lastShadeOpen = shadeOpen;
        if (dynamicIslandVisible || (pkg != null && pkg.contains("miui.systemui.plugin"))) {
            fsm.updateHyperIslandWindow(dynamicIslandVisible, now);
        }
        syncEnvironmentFromSystem(shadeOpen);
        mainHandler.post(this::refreshRenderState);
    }

    public void startTimer(int seconds) {
        if (seconds <= 0) {
            stopTimer();
            return;
        }
        timerRunning = true;
        timerIsStopwatch = false;
        timerTargetEpochMs = System.currentTimeMillis() + (seconds * 1000L);
        updateTimerTick();
        mainHandler.removeCallbacks(tickRunnable);
        mainHandler.post(tickRunnable);
    }

    public void toggleStopwatch() {
        if (timerRunning && timerIsStopwatch) {
            stopTimer();
        } else {
            timerRunning = true;
            timerIsStopwatch = true;
            stopwatchStartEpochMs = System.currentTimeMillis();
            updateTimerTick();
            mainHandler.removeCallbacks(tickRunnable);
            mainHandler.post(tickRunnable);
        }
    }

    public void stopTimer() {
        timerRunning = false;
        SmartIslandBus.getInstance().postTimer(null);
    }

    @Override
    public void onIslandDataChanged() {
        mainHandler.post(() -> {
            if (!attached) {
                return;
            }
            triggerThrottledHyperProbe();
            refreshRenderState();
            mainHandler.removeCallbacks(tickRunnable);
            mainHandler.postDelayed(tickRunnable, 500L);
        });
    }

    private void updateTimerTick() {
        if (!timerRunning || !prefs.isIslandTimerEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (timerIsStopwatch) {
            long sec = Math.max(0L, (now - stopwatchStartEpochMs) / 1000L);
            SmartIslandBus.getInstance().postTimer(
                    new IslandModels.TimerState(true, true, sec, IslandModels.TimerState.formatSeconds(sec))
            );
        } else {
            long remSec = Math.max(0L, (timerTargetEpochMs - now + 999L) / 1000L);
            if (remSec <= 0L) {
                timerRunning = false;
                SmartIslandBus.getInstance().postTimer(null);
                SmartIslandBus.getInstance().postChargingBt(
                        new IslandModels.ChargingBtInfo("Таймер", "Время вышло", now, now + 3500L)
                );
            } else {
                SmartIslandBus.getInstance().postTimer(
                        new IslandModels.TimerState(true, false, remSec, IslandModels.TimerState.formatSeconds(remSec))
                );
            }
        }
    }

    private void syncEnvironmentFromSystem(boolean shadeExpanded) {
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        boolean screenOn = pm == null || pm.isInteractive();
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        boolean locked = km != null && km.isKeyguardLocked();
        boolean landscape = ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        fsm.updateEnvironment(
                screenOn,
                locked,
                shadeExpanded,
                landscape,
                prefs.isIslandHideLockscreen(),
                prefs.isIslandHideLandscape()
        );
    }

    private void triggerThrottledHyperProbe() {
        IslandModels.HyperMode mode = IslandModels.HyperMode.fromPref(prefs.getIslandHyperMode());
        if (mode == IslandModels.HyperMode.ALWAYS_ON || !shell.isRootAvailable()) {
            return;
        }
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastHyperProbeMs < HYPER_PROBE_MIN_INTERVAL_MS) {
            return;
        }
        lastHyperProbeMs = now;
        bgExecutor.execute(() -> {
            ShellExecutor.ExecResult res = shell.exec(DUMPSYS_HYPER_CMD, 1500L);
            boolean active = res.isSuccess()
                    && HyperIslandCoexistenceController.parseDynamicIslandWindowActive(res.stdout);
            fsm.updateHyperIslandWindow(active, System.currentTimeMillis());
            mainHandler.post(this::refreshRenderState);
        });
    }

    private void applyHyperSuppressionIfNeeded() {
        IslandModels.HyperMode mode = IslandModels.HyperMode.fromPref(prefs.getIslandHyperMode());
        if (mode == IslandModels.HyperMode.SUPPRESS_HYPER && shell.isRootAvailable()) {
            bgExecutor.execute(() -> {
                if (prefs.getSavedSupportDynamicIsland() == null) {
                    ShellExecutor.ExecResult cur = shell.exec("settings get secure support_dynamic_island", 1500L);
                    String val = cur.isSuccess() ? cur.stdout.trim() : "1";
                    prefs.setSavedSupportDynamicIsland("0".equals(val) ? "0" : "1");
                }
                shell.exec("settings put secure support_dynamic_island 0", 1500L);
            });
        } else {
            restoreHyperSuppressionIfSaved();
        }
    }

    private void restoreHyperSuppressionIfSaved() {
        final String toRestore = prefs.getSavedSupportDynamicIsland();
        if (toRestore == null || !shell.isRootAvailable()) {
            return;
        }
        prefs.setSavedSupportDynamicIsland(null);
        final String safeVal = "0".equals(toRestore) ? "0" : "1";
        bgExecutor.execute(() -> shell.exec("settings put secure support_dynamic_island " + safeVal, 1500L));
    }

    private void refreshRenderState() {
        if (!attached || rootContainer == null) {
            return;
        }
        SmartIslandBus bus = SmartIslandBus.getInstance();
        IslandModels.IslandInput input = new IslandModels.IslandInput(
                prefs.isIslandMediaEnabled() ? bus.getCurrentMedia() : null,
                prefs.isIslandNotifEnabled() ? bus.getCurrentNotif() : null,
                prefs.isIslandTimerEnabled() ? bus.getCurrentTimer() : null,
                prefs.isIslandChargingEnabled() ? bus.getCurrentChargingBt() : null,
                prefs.isIslandShowIdle()
        );
        long now = System.currentTimeMillis();
        IslandModels.HyperMode mode = IslandModels.HyperMode.fromPref(prefs.getIslandHyperMode());
        IslandModels.IslandRenderState state = fsm.computeEffectiveState(input, mode, now);

        if (!state.visible) {
            if (currentlyShown) {
                currentlyShown = false;
                expanded = false;
                quickPanelMode = false;
                animateHide();
            } else {
                rootContainer.setVisibility(View.GONE);
                setTouchable(false);
            }
            mainHandler.removeCallbacks(yieldProbeRunnable);
            if (state.yieldedToHyperIsland && fsm.hasPendingContent(input, mode, now)) {
                // Keep polling HyperIsland (throttled at 700ms, screen-on only) until DynamicIslandWindow closes
                mainHandler.postDelayed(yieldProbeRunnable, HYPER_PROBE_MIN_INTERVAL_MS);
            }
            return;
        }
        mainHandler.removeCallbacks(yieldProbeRunnable);

        triggerThrottledHyperProbe();
        bindStateToViews(state);
        if (!currentlyShown) {
            currentlyShown = true;
            animateShow();
        } else {
            rootContainer.setVisibility(View.VISIBLE);
            setTouchable(true);
        }
    }

    private void bindStateToViews(IslandModels.IslandRenderState state) {
        if (state.primarySlot == IslandModels.IslandSlot.NOTIFICATION && state.notif != null) {
            leftLabel.setText(state.notif.title);
            rightBadge.setText(state.notif.text);
            rightBadge.setVisibility(state.notif.text.isEmpty() ? View.GONE : View.VISIBLE);
        } else if (state.primarySlot == IslandModels.IslandSlot.CHARGING_BT && state.chargingBt != null) {
            leftLabel.setText(state.chargingBt.label);
            rightBadge.setText(state.chargingBt.detail);
            rightBadge.setVisibility(View.VISIBLE);
        } else if (state.primarySlot == IslandModels.IslandSlot.MEDIA && state.media != null) {
            leftLabel.setText(state.media.title);
            if (state.dualTimerBadge && state.timer != null) {
                rightBadge.setText(state.timer.formatted);
                rightBadge.setVisibility(View.VISIBLE);
            } else {
                rightBadge.setText(state.media.playing ? "PLAY" : "PAUSE");
                rightBadge.setVisibility(View.VISIBLE);
            }
        } else if (state.primarySlot == IslandModels.IslandSlot.TIMER && state.timer != null) {
            leftLabel.setText(state.timer.isStopwatch ? "Секундомер" : "Таймер");
            rightBadge.setText(state.timer.formatted);
            rightBadge.setVisibility(View.VISIBLE);
        } else {
            leftLabel.setText("EM 2.0");
            rightBadge.setVisibility(View.GONE);
        }

        if (expanded) {
            expandedBox.setVisibility(View.VISIBLE);
            if (quickPanelMode) {
                rebuildQuickPanelContent();
            } else {
                rebuildExpandedSlotContent(state);
            }
        } else {
            expandedBox.setVisibility(View.GONE);
        }
        updateWindowPositionAndStyle();
    }

    private void rebuildExpandedSlotContent(IslandModels.IslandRenderState state) {
        expandedBox.removeAllViews();
        int pad = ThemeTokens.dp(ctx, 8);
        expandedBox.setPadding(pad, ThemeTokens.dp(ctx, 4), pad, pad);

        if (state.primarySlot == IslandModels.IslandSlot.MEDIA && state.media != null) {
            TextView sub = makeMonoText(state.media.artist.isEmpty() ? state.media.packageName : state.media.artist, TEXT_SECONDARY, 11f);
            expandedBox.addView(sub);

            LinearLayout controls = new LinearLayout(ctx);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER);
            controls.setPadding(0, ThemeTokens.dp(ctx, 8), 0, 0);

            SmartIslandBus.MediaTransportDelegate del = SmartIslandBus.getInstance().getMediaDelegate();
            controls.addView(makeIconButton(R.drawable.ic_prev, v -> {
                if (del != null) del.onPrevious();
            }));
            controls.addView(makeIconButton(state.media.playing ? R.drawable.ic_pause : R.drawable.ic_play, v -> {
                if (del != null) del.onPlayPause();
            }));
            controls.addView(makeIconButton(R.drawable.ic_next, v -> {
                if (del != null) del.onNext();
            }));
            expandedBox.addView(controls);
        } else if (state.primarySlot == IslandModels.IslandSlot.TIMER && state.timer != null) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView big = makeMonoText(state.timer.formatted, ACCENT, 18f);
            row.addView(big);
            TextView stopBtn = makeActionChip("Стоп", v -> {
                stopTimer();
                expanded = false;
                refreshRenderState();
            });
            row.addView(stopBtn);
            expandedBox.addView(row);
        } else if (state.primarySlot == IslandModels.IslandSlot.NOTIFICATION && state.notif != null) {
            TextView body = makeMonoText(state.notif.text, TEXT_PRIMARY, 12f);
            body.setMaxLines(3);
            expandedBox.addView(body);
            final String pkg = state.notif.packageName;
            TextView openBtn = makeActionChip("Открыть", v -> {
                SmartIslandBus.MediaTransportDelegate del = SmartIslandBus.getInstance().getMediaDelegate();
                if (del != null) del.onOpenPackage(pkg);
                expanded = false;
                SmartIslandBus.getInstance().clearNotification(state.notif.key);
            });
            expandedBox.addView(openBtn);
        }
    }

    private void rebuildQuickPanelContent() {
        expandedBox.removeAllViews();
        int pad = ThemeTokens.dp(ctx, 8);
        expandedBox.setPadding(pad, ThemeTokens.dp(ctx, 4), pad, pad);

        HardwareModels.TelemetrySnapshot snap = latestTelemetry;
        String stats = snap != null
                ? String.format(Locale.US, "%d FPS · %.1f°C · %+.1f W · %d Hz",
                snap.fps.fps, snap.battery.batteryTempC, snap.battery.watts, snap.refreshRateHz)
                : "Нет данных телеметрии";
        expandedBox.addView(makeMonoText(stats, ACCENT, 11f));

        LinearLayout profRow = new LinearLayout(ctx);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        profRow.setPadding(0, ThemeTokens.dp(ctx, 6), 0, 0);
        profRow.addView(makeActionChip("Эконом", v -> applyQuickProfile(CpuParser.PRESET_ECONOMY)));
        profRow.addView(makeActionChip("Баланс", v -> applyQuickProfile(CpuParser.PRESET_BALANCE)));
        profRow.addView(makeActionChip("Макс", v -> applyQuickProfile(CpuParser.PRESET_MAX)));
        expandedBox.addView(profRow);

        LinearLayout hzRow = new LinearLayout(ctx);
        hzRow.setOrientation(LinearLayout.HORIZONTAL);
        hzRow.setPadding(0, ThemeTokens.dp(ctx, 6), 0, 0);
        hzRow.addView(makeActionChip("60 Гц", v -> applyQuickRefresh(60)));
        hzRow.addView(makeActionChip("90 Гц", v -> applyQuickRefresh(90)));
        hzRow.addView(makeActionChip("120 Гц", v -> applyQuickRefresh(120)));
        expandedBox.addView(hzRow);
    }

    private void applyQuickProfile(String preset) {
        bgExecutor.execute(() -> new CpuRepository(shell).applyGlobalProfile(preset));
        expanded = false;
        quickPanelMode = false;
        refreshRenderState();
    }

    private void applyQuickRefresh(int hz) {
        if (!shell.isRootAvailable()) {
            return;
        }
        bgExecutor.execute(() -> shell.exec(
                "settings put system peak_refresh_rate " + hz + "; settings put system min_refresh_rate " + hz,
                2000L
        ));
        expanded = false;
        quickPanelMode = false;
        refreshRenderState();
    }

    private void buildViews() {
        rootContainer = new LinearLayout(ctx);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.setVisibility(View.GONE);
        rootContainer.setElevation(ThemeTokens.dpF(ctx, 6f));

        compactRow = new LinearLayout(ctx);
        compactRow.setOrientation(LinearLayout.HORIZONTAL);
        compactRow.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = ThemeTokens.dp(ctx, 14);
        compactRow.setPadding(hPad, 0, hPad, 0);

        leftLabel = new TextView(ctx);
        leftLabel.setTextColor(TEXT_PRIMARY);
        leftLabel.setTextSize(12f);
        leftLabel.setMaxLines(1);
        leftLabel.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        compactRow.addView(leftLabel, lpLeft);

        rightBadge = new TextView(ctx);
        rightBadge.setTextColor(ACCENT);
        rightBadge.setTextSize(11f);
        rightBadge.setTypeface(Typeface.MONOSPACE);
        rightBadge.setMaxLines(1);
        rightBadge.setPadding(ThemeTokens.dp(ctx, 10), 0, 0, 0);
        compactRow.addView(rightBadge);

        expandedBox = new LinearLayout(ctx);
        expandedBox.setOrientation(LinearLayout.VERTICAL);
        expandedBox.setVisibility(View.GONE);

        rootContainer.addView(compactRow);
        rootContainer.addView(expandedBox);

        final float[] downY = {0f};
        final float[] downX = {0f};
        rootContainer.setOnClickListener(v -> {
            quickPanelMode = false;
            expanded = !expanded;
            refreshRenderState();
        });
        rootContainer.setOnLongClickListener(v -> {
            quickPanelMode = true;
            expanded = true;
            refreshRenderState();
            return true;
        });
        rootContainer.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                downX[0] = ev.getRawX();
                downY[0] = ev.getRawY();
            } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                float dy = ev.getRawY() - downY[0];
                float dx = Math.abs(ev.getRawX() - downX[0]);
                if (dy < -ThemeTokens.dp(ctx, 24)) {
                    expanded = false;
                    quickPanelMode = false;
                    SmartIslandBus.getInstance().clearNotification(null);
                    refreshRenderState();
                    return true;
                }
                if (dx > ThemeTokens.dp(ctx, 48)) {
                    SmartIslandBus.getInstance().clearNotification(null);
                    refreshRenderState();
                    return true;
                }
            }
            return false;
        });
    }

    private WindowManager.LayoutParams createWindowParams() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                ThemeTokens.dp(ctx, prefs.getIslandWidthDp()),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        applyCutoutGeometry(lp);
        return lp;
    }

    private void updateWindowPositionAndStyle() {
        if (!attached || layoutParams == null || rootContainer == null) {
            return;
        }
        int baseWidthDp = expanded ? Math.max(260, prefs.getIslandWidthDp()) : prefs.getIslandWidthDp();
        layoutParams.width = ThemeTokens.dp(ctx, baseWidthDp);
        compactRow.setMinimumHeight(ThemeTokens.dp(ctx, prefs.getIslandHeightDp()));
        applyCutoutGeometry(layoutParams);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PILL_BG);
        bg.setStroke(ThemeTokens.dp(ctx, 1), PILL_BORDER);
        bg.setCornerRadius(ThemeTokens.dpF(ctx, expanded ? 20f : prefs.getIslandCornerRadiusDp()));
        rootContainer.setBackground(bg);

        try {
            wm.updateViewLayout(rootContainer, layoutParams);
        } catch (Exception ignored) {
        }
    }

    private void applyCutoutGeometry(WindowManager.LayoutParams lp) {
        int topY = ThemeTokens.dp(ctx, 6);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            WindowMetrics metrics = wm.getCurrentWindowMetrics();
            DisplayCutout cutout = metrics.getWindowInsets().getDisplayCutout();
            if (cutout != null) {
                Rect topRect = cutout.getBoundingRectTop();
                if (topRect.height() > 0) {
                    int pillH = ThemeTokens.dp(ctx, prefs.getIslandHeightDp());
                    topY = Math.max(0, (topRect.height() - pillH) / 2);
                }
            }
        }
        lp.x = prefs.getIslandOffsetX();
        lp.y = Math.max(0, topY + prefs.getIslandOffsetY());
    }

    private void animateShow() {
        setTouchable(true);
        rootContainer.animate().cancel();
        rootContainer.setAlpha(0f);
        rootContainer.setScaleX(0.92f);
        rootContainer.setScaleY(0.92f);
        rootContainer.setVisibility(View.VISIBLE);
        rootContainer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(YIELD_ANIM_MS)
                .setListener(null)
                .start();
    }

    private void animateHide() {
        setTouchable(false);
        rootContainer.animate().cancel();
        rootContainer.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(YIELD_ANIM_MS)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (!currentlyShown && rootContainer != null) {
                            rootContainer.setVisibility(View.GONE);
                        }
                    }
                })
                .start();
    }

    private void setTouchable(boolean touchable) {
        if (!attached || layoutParams == null || wm == null || rootContainer == null) {
            return;
        }
        int newFlags = touchable
                ? (layoutParams.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                : (layoutParams.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if (newFlags != layoutParams.flags) {
            layoutParams.flags = newFlags;
            try {
                wm.updateViewLayout(rootContainer, layoutParams);
            } catch (Exception ignored) {
            }
        }
    }

    private TextView makeMonoText(String text, int color, float sp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(sp);
        tv.setTypeface(Typeface.MONOSPACE);
        return tv;
    }

    private TextView makeActionChip(String label, View.OnClickListener listener) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextSize(11f);
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 6);
        tv.setPadding(hp, vp, hp, vp);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0xFF1D2127);
        gd.setStroke(ThemeTokens.dp(ctx, 1), PILL_BORDER);
        gd.setCornerRadius(ThemeTokens.dpF(ctx, 8f));
        tv.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = ThemeTokens.dp(ctx, 6);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }

    private ImageView makeIconButton(int drawableRes, View.OnClickListener listener) {
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(drawableRes);
        iv.setColorFilter(TEXT_PRIMARY);
        int size = ThemeTokens.dp(ctx, 44);
        int pad = ThemeTokens.dp(ctx, 10);
        iv.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.leftMargin = ThemeTokens.dp(ctx, 6);
        lp.rightMargin = ThemeTokens.dp(ctx, 6);
        iv.setLayoutParams(lp);
        iv.setOnClickListener(listener);
        return iv;
    }
}
