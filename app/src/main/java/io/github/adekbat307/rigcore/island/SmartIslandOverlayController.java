package io.github.adekbat307.rigcore.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.KeyguardManager;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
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
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.adekbat307.rigcore.R;
import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.ShellExecutor;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.CpuParser;
import io.github.adekbat307.rigcore.hardware.CpuRepository;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.ThermalControlEngine;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SmartIslandOverlayController implements SmartIslandBus.Listener {

    private static final long YIELD_ANIM_MS = 140L;
    private static final long HYPER_PROBE_MIN_INTERVAL_MS = 700L;
    private static final String DUMPSYS_HYPER_CMD =
            "dumpsys window windows 2>/dev/null | awk '/DynamicIslandWindow/,/isOnScreen=/'";

    private static final int PILL_BG = 0xFF0A0B0D;
    private static final int PILL_PURE_BLACK = 0xFF000000;
    private static final int PILL_BORDER = 0xFF262B33;
    private static final int TEXT_PRIMARY = 0xFFECEFF2;
    private static final int TEXT_SECONDARY = 0xFF8B949E;

    private final Context ctx;
    private final AppPrefs prefs;
    private final ShellExecutor shell;
    private final WindowManager wm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final HyperIslandCoexistenceController fsm = new HyperIslandCoexistenceController();

    private ExecutorService bgExecutor;

    private LinearLayout rootContainer;
    private LinearLayout compactRow;
    private ImageView leftIconView;
    private TextView leftLabel;
    private View cutoutSpacer;
    private EqualizerBarsView equalizerView;
    private TextView rightBadge;
    private LinearLayout expandedBox;
    private WindowManager.LayoutParams layoutParams;
    private GradientDrawable cachedPillBg;

    private boolean attached = false;
    private boolean expanded = false;
    private boolean quickPanelMode = false;
    private boolean currentlyShown = false;
    private boolean lastShadeOpen = false;
    private long lastHyperProbeMs = 0L;
    private int lastAppliedWidth = -1;
    private int lastAppliedX = Integer.MIN_VALUE;
    private int lastAppliedY = Integer.MIN_VALUE;
    private float currentCornerRadiusPx = 0f;
    private String lastAppliedStyleKey = "";
    private IslandModels.IslandSlot lastRenderedSlot = IslandModels.IslandSlot.IDLE;
    private ValueAnimator morphAnimator;
    private Bitmap lastRawArtRef;
    private Bitmap cachedRoundedArt;
    private volatile HardwareModels.TelemetrySnapshot latestTelemetry;
    private volatile String liveDiagnosticStatus = "Ожидание событий";

    private boolean timerRunning = false;
    private boolean timerIsStopwatch = false;
    private long timerTargetEpochMs = 0L;
    private long stopwatchStartEpochMs = 0L;
    private long lastChargingPlugState = -1L;

    private final Runnable yieldProbeRunnable = () -> {
        if (!attached) return;
        triggerThrottledHyperProbe();
        refreshRenderState();
    };

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!attached) return;
            updateTimerTick();
            boolean eqActive = equalizerView != null && equalizerView.getVisibility() == View.VISIBLE;
            if (eqActive) {
                equalizerView.step();
            }
            refreshRenderState();
            if (timerRunning || currentlyShown) {
                mainHandler.postDelayed(this, eqActive ? 120L : 400L);
            }
        }
    };

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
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
                    String title = plugged != 0 ? "Зарядка" : "От сети";
                    String detail = pct + "%";
                    HardwareModels.TelemetrySnapshot snap = latestTelemetry;
                    if (snap != null && Math.abs(snap.battery.watts) > 0.2f) {
                        detail = String.format(Locale.US, "%+.1fW · %d%%", snap.battery.watts, pct);
                    }
                    SmartIslandBus.getInstance().postChargingBt(
                            new IslandModels.ChargingBtInfo(title, detail, now, now + 3500L)
                    );
                }
                lastChargingPlugState = plugged;
            } else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action) && prefs.isIslandChargingEnabled()) {
                String devName = "Устройство";
                try {
                    BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (dev != null && dev.getName() != null && !dev.getName().isEmpty()) {
                        devName = dev.getName();
                    }
                } catch (SecurityException ignored) {
                }
                long now = System.currentTimeMillis();
                SmartIslandBus.getInstance().postChargingBt(
                        new IslandModels.ChargingBtInfo("Bluetooth", devName, now, now + 3500L)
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

    public String getLiveDiagnosticStatus() {
        return liveDiagnosticStatus;
    }

    public void postTestBanner() {
        long now = System.currentTimeMillis();
        long durMs = prefs.getIslandNotifAutoHideSec() * 1000L;
        SmartIslandBus.getInstance().postChargingBt(
                new IslandModels.ChargingBtInfo("RigCore 2.3", "Сплит · Пружина", now, now + durMs)
        );
    }

    public void attach() {
        mainHandler.post(() -> {
            if (attached || wm == null || !prefs.isIslandEnabled()) {
                return;
            }
            if (bgExecutor == null || bgExecutor.isShutdown()) {
                bgExecutor = Executors.newSingleThreadExecutor();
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ctx.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    ctx.registerReceiver(systemReceiver, filter);
                }
            } catch (Exception ignored) {
            }

            SmartIslandBus.getInstance().addListener(this);
            applyHyperSuppressionIfNeeded();
            syncEnvironmentFromSystem(lastShadeOpen);
            refreshRenderState();
        });
    }

    public void detach() {
        mainHandler.post(() -> {
            if (!attached) return;
            if (morphAnimator != null) {
                morphAnimator.cancel();
                morphAnimator = null;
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
            if (bgExecutor != null) {
                bgExecutor.shutdownNow();
                bgExecutor = null;
            }
            attached = false;
            currentlyShown = false;
            expanded = false;
            quickPanelMode = false;
            lastAppliedStyleKey = "";
            liveDiagnosticStatus = "Отключён";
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
            lastAppliedStyleKey = "";
            applyHyperSuppressionIfNeeded();
            syncEnvironmentFromSystem(lastShadeOpen);
            updateWindowPositionAndStyleIfChanged();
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

    public void addMinuteToTimer() {
        if (timerRunning && !timerIsStopwatch) {
            timerTargetEpochMs += 60_000L;
            updateTimerTick();
        }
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
            if (!attached) return;
            triggerThrottledHyperProbe();
            refreshRenderState();
            mainHandler.removeCallbacks(tickRunnable);
            mainHandler.postDelayed(tickRunnable, 400L);
        });
    }

    private void updateTimerTick() {
        if (!timerRunning || !prefs.isIslandTimerEnabled()) return;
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
                        new IslandModels.ChargingBtInfo("Таймер", "Время вышло", now, now + 4000L)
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
        if (mode == IslandModels.HyperMode.ALWAYS_ON || !shell.peekRootAvailable() || bgExecutor == null) {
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
        try {
            bgExecutor.execute(() -> {
                ShellExecutor.ExecResult res = shell.exec(DUMPSYS_HYPER_CMD, 1500L);
                boolean active = res.isSuccess()
                        && HyperIslandCoexistenceController.parseDynamicIslandWindowActive(res.stdout);
                fsm.updateHyperIslandWindow(active, System.currentTimeMillis());
                mainHandler.post(this::refreshRenderState);
            });
        } catch (Exception ignored) {
        }
    }

    private void applyHyperSuppressionIfNeeded() {
        IslandModels.HyperMode mode = IslandModels.HyperMode.fromPref(prefs.getIslandHyperMode());
        if (mode == IslandModels.HyperMode.SUPPRESS_HYPER && shell.peekRootAvailable() && bgExecutor != null) {
            try {
                bgExecutor.execute(() -> {
                    if (prefs.getSavedSupportDynamicIsland() == null) {
                        ShellExecutor.ExecResult cur = shell.exec("settings get secure support_dynamic_island", 1500L);
                        String val = cur.isSuccess() ? cur.stdout.trim() : "1";
                        prefs.setSavedSupportDynamicIsland("0".equals(val) ? "0" : "1");
                    }
                    shell.exec("settings put secure support_dynamic_island 0", 1500L);
                });
            } catch (Exception ignored) {
            }
        } else {
            restoreHyperSuppressionIfSaved();
        }
    }

    private void restoreHyperSuppressionIfSaved() {
        final String toRestore = prefs.getSavedSupportDynamicIsland();
        if (toRestore == null || !shell.peekRootAvailable()) return;
        prefs.setSavedSupportDynamicIsland(null);
        final String safeVal = "0".equals(toRestore) ? "0" : "1";
        new Thread(() -> shell.exec("settings put secure support_dynamic_island " + safeVal, 1500L), "rigcore-hyper-restore").start();
    }

    private void refreshRenderState() {
        if (!attached || rootContainer == null) return;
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
                liveDiagnosticStatus = "Уступает системному HyperIsland";
                mainHandler.postDelayed(yieldProbeRunnable, HYPER_PROBE_MIN_INTERVAL_MS);
            } else {
                liveDiagnosticStatus = state.yieldedToHyperIsland ? "Уступает HyperIsland" : "Скрыт в простое";
            }
            return;
        }

        mainHandler.removeCallbacks(yieldProbeRunnable);
        liveDiagnosticStatus = "Активен · " + state.primarySlot.name();
        triggerThrottledHyperProbe();
        boolean slotChanged = currentlyShown && state.primarySlot != lastRenderedSlot;
        lastRenderedSlot = state.primarySlot;
        bindStateToViews(state);
        if (!currentlyShown) {
            currentlyShown = true;
            animateShow();
        } else {
            rootContainer.setVisibility(View.VISIBLE);
            setTouchable(true);
            if (slotChanged) {
                pulseSlotChange();
            }
        }
    }

    private void bindStateToViews(IslandModels.IslandRenderState state) {
        ThemeTokens.Palette pal = ThemeTokens.Palette.forPrefs(prefs);
        int accent = pal.accent;
        rightBadge.setTextColor(accent);
        equalizerView.setBarColor(accent);

        boolean splitMode = prefs.isIslandSplitCutout() && !expanded;
        int cutoutPx = getCutoutWidthPx();
        cutoutSpacer.setVisibility(splitMode && cutoutPx > 0 ? View.VISIBLE : View.GONE);
        if (splitMode && cutoutPx > 0) {
            LinearLayout.LayoutParams sp = (LinearLayout.LayoutParams) cutoutSpacer.getLayoutParams();
            int targetW = cutoutPx + ThemeTokens.dp(ctx, 12);
            if (sp.width != targetW) {
                sp.width = targetW;
                cutoutSpacer.setLayoutParams(sp);
            }
        }

        leftIconView.setVisibility(View.GONE);
        equalizerView.setVisibility(View.GONE);

        if (state.primarySlot == IslandModels.IslandSlot.NOTIFICATION && state.notif != null) {
            leftIconView.setImageResource(R.drawable.ic_island);
            leftIconView.setColorFilter(accent);
            leftIconView.setVisibility(View.VISIBLE);
            leftLabel.setText(state.notif.title);
            rightBadge.setText(state.notif.text);
            rightBadge.setVisibility(state.notif.text.isEmpty() ? View.GONE : View.VISIBLE);
        } else if (state.primarySlot == IslandModels.IslandSlot.CHARGING_BT && state.chargingBt != null) {
            leftIconView.setImageResource(R.drawable.ic_bolt);
            leftIconView.setColorFilter(accent);
            leftIconView.setVisibility(View.VISIBLE);
            leftLabel.setText(state.chargingBt.label);
            rightBadge.setText(state.chargingBt.detail);
            rightBadge.setVisibility(View.VISIBLE);
        } else if (state.primarySlot == IslandModels.IslandSlot.MEDIA && state.media != null) {
            Object artObj = SmartIslandBus.getInstance().getCurrentMediaArtBitmap();
            if (artObj instanceof Bitmap && !((Bitmap) artObj).isRecycled()) {
                leftIconView.clearColorFilter();
                leftIconView.setImageBitmap(getRoundedArt((Bitmap) artObj));
                leftIconView.setVisibility(View.VISIBLE);
            } else {
                leftIconView.setImageResource(state.media.playing ? R.drawable.ic_play : R.drawable.ic_pause);
                leftIconView.setColorFilter(accent);
                leftIconView.setVisibility(View.VISIBLE);
            }
            leftLabel.setText(state.media.title);
            if (state.dualTimerBadge && state.timer != null) {
                rightBadge.setText(state.timer.formatted);
                rightBadge.setVisibility(View.VISIBLE);
            } else if (state.media.playing) {
                equalizerView.setVisibility(View.VISIBLE);
                rightBadge.setVisibility(View.GONE);
            } else {
                rightBadge.setText("PAUSE");
                rightBadge.setVisibility(View.VISIBLE);
            }
        } else if (state.primarySlot == IslandModels.IslandSlot.TIMER && state.timer != null) {
            leftIconView.setImageResource(R.drawable.ic_timer);
            leftIconView.setColorFilter(accent);
            leftIconView.setVisibility(View.VISIBLE);
            leftLabel.setText(state.timer.isStopwatch ? "Сек." : "Таймер");
            rightBadge.setText(state.timer.formatted);
            rightBadge.setVisibility(View.VISIBLE);
        } else {
            leftIconView.setImageResource(R.drawable.ic_dashboard);
            leftIconView.setColorFilter(accent);
            leftIconView.setVisibility(View.VISIBLE);
            leftLabel.setText("RigCore");
            rightBadge.setVisibility(View.GONE);
        }

        boolean wasExpandedVisible = expandedBox.getVisibility() == View.VISIBLE;
        if (expanded) {
            expandedBox.setVisibility(View.VISIBLE);
            if (quickPanelMode) {
                rebuildQuickPanelContent();
            } else {
                rebuildExpandedSlotContent(state, accent);
            }
            if (!wasExpandedVisible) {
                expandedBox.setAlpha(0f);
                expandedBox.setTranslationY(-ThemeTokens.dpF(ctx, 6f));
                expandedBox.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(animDurationMs())
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .start();
            }
        } else {
            expandedBox.setVisibility(View.GONE);
        }
        updateWindowPositionAndStyleIfChanged();
    }

    private void rebuildExpandedSlotContent(IslandModels.IslandRenderState state, int accent) {
        expandedBox.removeAllViews();
        int pad = ThemeTokens.dp(ctx, 12);
        expandedBox.setPadding(pad, ThemeTokens.dp(ctx, 4), pad, pad);

        if (state.primarySlot == IslandModels.IslandSlot.MEDIA && state.media != null) {
            LinearLayout mediaInfoRow = new LinearLayout(ctx);
            mediaInfoRow.setOrientation(LinearLayout.HORIZONTAL);
            mediaInfoRow.setGravity(Gravity.CENTER_VERTICAL);

            Object artObj = SmartIslandBus.getInstance().getCurrentMediaArtBitmap();
            if (artObj instanceof Bitmap && !((Bitmap) artObj).isRecycled()) {
                ImageView artIv = new ImageView(ctx);
                artIv.setImageBitmap(getRoundedArt((Bitmap) artObj));
                artIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                        ThemeTokens.dp(ctx, 44), ThemeTokens.dp(ctx, 44));
                alp.rightMargin = ThemeTokens.dp(ctx, 10);
                mediaInfoRow.addView(artIv, alp);
            }

            LinearLayout metaCol = new LinearLayout(ctx);
            metaCol.setOrientation(LinearLayout.VERTICAL);
            TextView t = makeMonoText(state.media.title, TEXT_PRIMARY, 13f);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            TextView a = makeMonoText(state.media.artist.isEmpty() ? state.media.packageName : state.media.artist, TEXT_SECONDARY, 11f);
            a.setMaxLines(1);
            a.setEllipsize(TextUtils.TruncateAt.END);
            metaCol.addView(t);
            metaCol.addView(a);
            mediaInfoRow.addView(metaCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            expandedBox.addView(mediaInfoRow);

            LinearLayout controls = new LinearLayout(ctx);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER);
            controls.setPadding(0, ThemeTokens.dp(ctx, 8), 0, 0);

            SmartIslandBus.MediaTransportDelegate del = SmartIslandBus.getInstance().getMediaDelegate();
            controls.addView(makeIconButton(R.drawable.ic_prev, v -> { if (del != null) del.onPrevious(); }));
            controls.addView(makeIconButton(state.media.playing ? R.drawable.ic_pause : R.drawable.ic_play, v -> { if (del != null) del.onPlayPause(); }));
            controls.addView(makeIconButton(R.drawable.ic_next, v -> { if (del != null) del.onNext(); }));
            final String pkg = state.media.packageName;
            controls.addView(makeActionChip("Открыть", v -> {
                if (del != null) del.onOpenPackage(pkg);
                expanded = false;
                refreshRenderState();
            }));
            expandedBox.addView(controls);
        } else if (state.primarySlot == IslandModels.IslandSlot.TIMER && state.timer != null) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView big = makeMonoText(state.timer.formatted, accent, 20f);
            row.addView(big, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (!state.timer.isStopwatch) {
                row.addView(makeActionChip("+1м", v -> addMinuteToTimer()));
            }
            row.addView(makeActionChip("Стоп", v -> {
                stopTimer();
                expanded = false;
                refreshRenderState();
            }));
            expandedBox.addView(row);
        } else if (state.primarySlot == IslandModels.IslandSlot.NOTIFICATION && state.notif != null) {
            TextView body = makeMonoText(state.notif.text, TEXT_PRIMARY, 12f);
            body.setMaxLines(4);
            expandedBox.addView(body);
            LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setPadding(0, ThemeTokens.dp(ctx, 8), 0, 0);
            final String pkg = state.notif.packageName;
            final String key = state.notif.key;
            btnRow.addView(makeActionChip("Открыть", v -> {
                SmartIslandBus.MediaTransportDelegate del = SmartIslandBus.getInstance().getMediaDelegate();
                if (del != null) del.onOpenPackage(pkg);
                expanded = false;
                SmartIslandBus.getInstance().clearNotification(key);
            }));
            btnRow.addView(makeActionChip("Скрыть", v -> {
                expanded = false;
                SmartIslandBus.getInstance().clearNotification(key);
            }));
            expandedBox.addView(btnRow);
        } else if (state.primarySlot == IslandModels.IslandSlot.CHARGING_BT && state.chargingBt != null) {
            TextView detail = makeMonoText(state.chargingBt.label + " · " + state.chargingBt.detail, accent, 12f);
            expandedBox.addView(detail);
            HardwareModels.TelemetrySnapshot snap = latestTelemetry;
            if (snap != null) {
                expandedBox.addView(makeMonoText(
                        String.format(Locale.US, "Батарея: %d%% · %.1f°C · %.2fV", snap.battery.levelPct, snap.battery.batteryTempC, snap.battery.voltageV),
                        TEXT_SECONDARY, 11f
                ));
            }
        } else {
            rebuildQuickPanelContent();
        }
    }

    private void rebuildQuickPanelContent() {
        expandedBox.removeAllViews();
        int pad = ThemeTokens.dp(ctx, 12);
        expandedBox.setPadding(pad, ThemeTokens.dp(ctx, 4), pad, pad);
        int accent = ThemeTokens.Palette.forPrefs(prefs).accent;

        HardwareModels.TelemetrySnapshot snap = latestTelemetry;
        String stats = snap != null
                ? String.format(Locale.US, "%d FPS · %.1f°C · %+.1fW · CPU %dMHz · %dHz",
                snap.fps.fps, snap.battery.batteryTempC, snap.battery.watts, snap.cpuPeakMhz, snap.refreshRateHz)
                : "Телеметрия активна в приложении или при включённом HUD";
        expandedBox.addView(makeMonoText(stats, accent, 11f));

        LinearLayout profRow = new LinearLayout(ctx);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        profRow.setPadding(0, ThemeTokens.dp(ctx, 8), 0, 0);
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
        hzRow.addView(makeActionChip("HUD", v -> {
            prefs.setHudEnabled(!prefs.isHudEnabled());
            CoreForegroundService.syncService(ctx);
            expanded = false;
            quickPanelMode = false;
            refreshRenderState();
        }));
        expandedBox.addView(hzRow);

        LinearLayout thRow = new LinearLayout(ctx);
        thRow.setOrientation(LinearLayout.HORIZONTAL);
        thRow.setPadding(0, ThemeTokens.dp(ctx, 6), 0, 0);
        thRow.addView(makeActionChip("Термо Сток", v -> applyQuickThermal(ThermalControlEngine.ThermalProfile.STOCK)));
        thRow.addView(makeActionChip("Игровой", v -> applyQuickThermal(ThermalControlEngine.ThermalProfile.GAMING)));
        thRow.addView(makeActionChip("Без лим.", v -> applyQuickThermal(ThermalControlEngine.ThermalProfile.NO_LIMITS)));
        expandedBox.addView(thRow);
    }

    private void applyQuickThermal(ThermalControlEngine.ThermalProfile profile) {
        if (bgExecutor != null) {
            try {
                bgExecutor.execute(() -> ThermalControlEngine.applyProfile(shell, profile));
            } catch (Exception ignored) {
            }
        }
        expanded = false;
        quickPanelMode = false;
        refreshRenderState();
    }

    private Bitmap getRoundedArt(Bitmap src) {
        if (src == null || src.isRecycled()) return src;
        if (src == lastRawArtRef && cachedRoundedArt != null && !cachedRoundedArt.isRecycled()) {
            return cachedRoundedArt;
        }
        try {
            int size = Math.min(src.getWidth(), src.getHeight());
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            pt.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            float rad = size * 0.28f;
            c.drawRoundRect(new RectF(0f, 0f, size, size), rad, rad, pt);
            lastRawArtRef = src;
            cachedRoundedArt = out;
            return out;
        } catch (Exception ignored) {
            return src;
        }
    }

    private void applyQuickProfile(String preset) {
        if (bgExecutor != null) {
            try {
                bgExecutor.execute(() -> new CpuRepository(shell).applyGlobalProfile(preset));
            } catch (Exception ignored) {
            }
        }
        expanded = false;
        quickPanelMode = false;
        refreshRenderState();
    }

    private void applyQuickRefresh(int hz) {
        if (!shell.peekRootAvailable() || bgExecutor == null) return;
        try {
            bgExecutor.execute(() -> shell.exec(
                    "settings put system peak_refresh_rate " + hz + "; settings put system min_refresh_rate " + hz,
                    2000L
            ));
        } catch (Exception ignored) {
        }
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
        int hPad = ThemeTokens.dp(ctx, 12);
        compactRow.setPadding(hPad, 0, hPad, 0);

        leftIconView = new ImageView(ctx);
        leftIconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                ThemeTokens.dp(ctx, 18), ThemeTokens.dp(ctx, 18));
        iconLp.rightMargin = ThemeTokens.dp(ctx, 6);
        compactRow.addView(leftIconView, iconLp);

        leftLabel = new TextView(ctx);
        leftLabel.setTextColor(TEXT_PRIMARY);
        leftLabel.setTextSize(12f);
        leftLabel.setMaxLines(1);
        leftLabel.setEllipsize(TextUtils.TruncateAt.END);
        compactRow.addView(leftLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        cutoutSpacer = new View(ctx);
        cutoutSpacer.setVisibility(View.GONE);
        compactRow.addView(cutoutSpacer, new LinearLayout.LayoutParams(ThemeTokens.dp(ctx, 32), 1));

        equalizerView = new EqualizerBarsView(ctx);
        equalizerView.setVisibility(View.GONE);
        LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams(
                ThemeTokens.dp(ctx, 26), ThemeTokens.dp(ctx, 16));
        eqLp.leftMargin = ThemeTokens.dp(ctx, 6);
        compactRow.addView(equalizerView, eqLp);

        rightBadge = new TextView(ctx);
        rightBadge.setTextSize(11f);
        rightBadge.setTypeface(Typeface.MONOSPACE);
        rightBadge.setMaxLines(1);
        rightBadge.setEllipsize(TextUtils.TruncateAt.END);
        rightBadge.setPadding(ThemeTokens.dp(ctx, 8), 0, 0, 0);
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
                ThemeTokens.dp(ctx, Math.max(180, prefs.getIslandWidthDp())),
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

    private long animDurationMs() {
        String anim = prefs.getIslandAnimStyle();
        if (AppPrefs.ISLAND_ANIM_SNAPPY.equals(anim)) return 145L;
        if (AppPrefs.ISLAND_ANIM_SMOOTH.equals(anim)) return 260L;
        return 300L; // SPRING
    }

    private Interpolator animInterpolator() {
        String anim = prefs.getIslandAnimStyle();
        if (AppPrefs.ISLAND_ANIM_SPRING.equals(anim)) {
            return new OvershootInterpolator(1.1f);
        }
        return new DecelerateInterpolator(1.8f);
    }

    private void updateWindowPositionAndStyleIfChanged() {
        if (!attached || layoutParams == null || rootContainer == null) return;
        int minSplitW = prefs.isIslandSplitCutout() ? 204 : 136;
        int targetWidthDp = expanded ? Math.max(304, prefs.getIslandWidthDp()) : Math.max(minSplitW, prefs.getIslandWidthDp());
        int targetWidthPx = ThemeTokens.dp(ctx, targetWidthDp);
        int targetHeightPx = ThemeTokens.dp(ctx, prefs.getIslandHeightDp());

        String visualStyle = prefs.getIslandVisualStyle();
        int accent = ThemeTokens.Palette.forPrefs(prefs).accent;
        float radiusDp = expanded ? 24f : prefs.getIslandCornerRadiusDp();
        float targetRadiusPx = ThemeTokens.dpF(ctx, radiusDp);
        int bgAlphaPct = prefs.getIslandBgAlphaPct();
        int borderDp = prefs.getIslandBorderStrokeDp();
        int textIdx = prefs.getIslandTextSizeIdx();
        String styleKey = visualStyle + "|" + accent + "|" + radiusDp + "|" + expanded
                + "|" + targetHeightPx + "|" + bgAlphaPct + "|" + borderDp + "|" + textIdx;

        if (!styleKey.equals(lastAppliedStyleKey)) {
            lastAppliedStyleKey = styleKey;
            compactRow.setMinimumHeight(targetHeightPx);
            float mainSp = textIdx == 0 ? 11f : (textIdx == 2 ? 14f : 12.5f);
            float badgeSp = textIdx == 0 ? 10f : (textIdx == 2 ? 12.5f : 11f);
            leftLabel.setTextSize(mainSp);
            rightBadge.setTextSize(badgeSp);

            boolean isGlass = AppPrefs.ISLAND_STYLE_FROST_GLASS.equals(visualStyle);
            if (isGlass) {
                int topA = Math.round(Math.min(100, bgAlphaPct) * 205f / 100f);
                int botA = Math.round(Math.min(100, bgAlphaPct) * 230f / 100f);
                int topC = (topA << 24) | 0x1A222E;
                int botC = (botA << 24) | 0x0B0E14;
                cachedPillBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topC, botC});
                int rim = expanded ? ((0x99 << 24) | (accent & 0x00FFFFFF)) : 0x55FFFFFF;
                cachedPillBg.setStroke(Math.max(1, ThemeTokens.dp(ctx, Math.max(1, borderDp))), rim);
            } else {
                cachedPillBg = new GradientDrawable();
                int alphaByte = Math.round(bgAlphaPct * 255f / 100f);
                int baseRgb = AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(visualStyle)
                        ? (PILL_PURE_BLACK & 0x00FFFFFF)
                        : (PILL_BG & 0x00FFFFFF);
                int bgColor = (alphaByte << 24) | baseRgb;
                cachedPillBg.setColor(bgColor);

                if (AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(visualStyle) || borderDp <= 0) {
                    cachedPillBg.setStroke(0, 0);
                } else if (AppPrefs.ISLAND_STYLE_ACCENT_RING.equals(visualStyle)) {
                    cachedPillBg.setStroke(ThemeTokens.dp(ctx, borderDp), accent);
                } else {
                    cachedPillBg.setStroke(ThemeTokens.dp(ctx, borderDp), PILL_BORDER);
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    if (isGlass) {
                        layoutParams.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                        layoutParams.setBlurBehindRadius(36);
                    } else {
                        layoutParams.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                        layoutParams.setBlurBehindRadius(0);
                    }
                } catch (Exception ignored) {
                }
            }
            if (currentCornerRadiusPx <= 0f) {
                currentCornerRadiusPx = targetRadiusPx;
            }
            cachedPillBg.setCornerRadius(currentCornerRadiusPx);
            rootContainer.setBackground(cachedPillBg);
        }

        applyCutoutGeometry(layoutParams);
        boolean posChanged = (layoutParams.x != lastAppliedX || layoutParams.y != lastAppliedY);
        boolean widthChanged = (lastAppliedWidth > 0 && targetWidthPx != lastAppliedWidth);

        if (widthChanged && currentlyShown) {
            final int startW = layoutParams.width > 0 ? layoutParams.width : lastAppliedWidth;
            final float startR = currentCornerRadiusPx > 0f ? currentCornerRadiusPx : targetRadiusPx;
            if (morphAnimator != null) {
                morphAnimator.cancel();
            }
            lastAppliedWidth = targetWidthPx;
            lastAppliedX = layoutParams.x;
            lastAppliedY = layoutParams.y;
            morphAnimator = ValueAnimator.ofFloat(0f, 1f);
            morphAnimator.setDuration(animDurationMs());
            morphAnimator.setInterpolator(animInterpolator());
            morphAnimator.addUpdateListener(anim -> {
                if (!attached || rootContainer == null || layoutParams == null || wm == null) return;
                float t = (float) anim.getAnimatedValue();
                int curW = Math.max(ThemeTokens.dp(ctx, 96), Math.round(startW + (targetWidthPx - startW) * t));
                float curR = Math.max(ThemeTokens.dpF(ctx, 8f), startR + (targetRadiusPx - startR) * t);
                currentCornerRadiusPx = curR;
                if (cachedPillBg != null) {
                    cachedPillBg.setCornerRadius(curR);
                }
                layoutParams.width = curW;
                try {
                    wm.updateViewLayout(rootContainer, layoutParams);
                } catch (Exception ignored) {
                }
            });
            morphAnimator.start();
        } else if (layoutParams.width != targetWidthPx || posChanged || Math.abs(currentCornerRadiusPx - targetRadiusPx) > 0.5f) {
            layoutParams.width = targetWidthPx;
            currentCornerRadiusPx = targetRadiusPx;
            if (cachedPillBg != null) {
                cachedPillBg.setCornerRadius(targetRadiusPx);
            }
            lastAppliedWidth = layoutParams.width;
            lastAppliedX = layoutParams.x;
            lastAppliedY = layoutParams.y;
            try {
                wm.updateViewLayout(rootContainer, layoutParams);
            } catch (Exception ignored) {
            }
        }
    }

    private int getCutoutWidthPx() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            WindowMetrics metrics = wm.getCurrentWindowMetrics();
            DisplayCutout cutout = metrics.getWindowInsets().getDisplayCutout();
            if (cutout != null) {
                Rect topRect = cutout.getBoundingRectTop();
                if (topRect.width() > 0 && topRect.height() > 0) {
                    return topRect.width();
                }
            }
        }
        return 0;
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
        rootContainer.setScaleX(0.84f);
        rootContainer.setScaleY(0.84f);
        rootContainer.setTranslationY(-ThemeTokens.dpF(ctx, 10f));
        rootContainer.setVisibility(View.VISIBLE);
        rootContainer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(animDurationMs())
                .setInterpolator(animInterpolator())
                .setListener(null)
                .start();
    }

    private void pulseSlotChange() {
        rootContainer.animate().cancel();
        rootContainer.animate()
                .scaleX(1.045f)
                .scaleY(1.035f)
                .setDuration(110L)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (rootContainer != null && currentlyShown) {
                            rootContainer.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(160L)
                                    .setInterpolator(animInterpolator())
                                    .setListener(null)
                                    .start();
                        }
                    }
                })
                .start();
    }

    private void animateHide() {
        setTouchable(false);
        rootContainer.animate().cancel();
        rootContainer.animate()
                .alpha(0f)
                .scaleX(0.86f)
                .scaleY(0.86f)
                .translationY(-ThemeTokens.dpF(ctx, 8f))
                .setDuration(YIELD_ANIM_MS)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (!currentlyShown && rootContainer != null) {
                            rootContainer.setVisibility(View.GONE);
                            rootContainer.setTranslationY(0f);
                        }
                    }
                }).start();
    }

    private void setTouchable(boolean touchable) {
        if (!attached || layoutParams == null || wm == null || rootContainer == null) return;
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
        tv.setTypeface(ThemeTokens.monoFont(ctx, false));
        return tv;
    }

    private TextView makeActionChip(String label, View.OnClickListener listener) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextSize(12f);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(ThemeTokens.dp(ctx, 44));
        int hp = ThemeTokens.dp(ctx, 12);
        int vp = ThemeTokens.dp(ctx, 8);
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
        lp.leftMargin = ThemeTokens.dp(ctx, 4);
        lp.rightMargin = ThemeTokens.dp(ctx, 4);
        iv.setLayoutParams(lp);
        iv.setOnClickListener(listener);
        return iv;
    }

    private static final class EqualizerBarsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private double phaseRad = 0.0;

        EqualizerBarsView(Context context) {
            super(context);
            paint.setColor(0xFFE09638);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(ThemeTokens.dpF(context, 2.2f));
        }

        void setBarColor(int color) {
            paint.setColor(color);
            invalidate();
        }

        void step() {
            phaseRad += 0.65;
            if (phaseRad > Math.PI * 20.0) {
                phaseRad -= Math.PI * 20.0;
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            final int bars = 5;
            float gap = w / (float) (bars + 1);
            float centerY = h * 0.5f;
            float maxHalf = Math.max(2f, h * 0.44f);
            for (int i = 0; i < bars; i++) {
                double wave = 0.5 + 0.5 * Math.sin(phaseRad + i * 1.15);
                float halfH = (float) (maxHalf * (0.24 + 0.76 * wave));
                float x = gap * (i + 1);
                canvas.drawLine(x, centerY - halfH, x, centerY + halfH, paint);
            }
        }
    }
}
