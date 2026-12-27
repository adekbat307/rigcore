package io.github.adekbat307.rigcore.core;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import io.github.adekbat307.rigcore.R;
import io.github.adekbat307.rigcore.gamespace.RigCoreAccessibilityService;
import io.github.adekbat307.rigcore.gamespace.GameDrawerController;
import io.github.adekbat307.rigcore.gamespace.GameModels;
import io.github.adekbat307.rigcore.gamespace.GameProfileStore;
import io.github.adekbat307.rigcore.gamespace.GameSessionManager;
import io.github.adekbat307.rigcore.gamespace.HyperCoolBridge;
import io.github.adekbat307.rigcore.hardware.CpuRepository;
import io.github.adekbat307.rigcore.hardware.GpuRepository;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.TelemetryReader;
import io.github.adekbat307.rigcore.overlay.OverlayHudController;
import io.github.adekbat307.rigcore.ui.MainActivity;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CoreForegroundService extends Service {

    public static final String ACTION_SYNC = "io.github.adekbat307.rigcore.ACTION_SYNC";
    public static final String ACTION_TOGGLE_HUD = "io.github.adekbat307.rigcore.ACTION_TOGGLE_HUD";
    public static final String ACTION_TOGGLE_PASSTHROUGH = "io.github.adekbat307.rigcore.ACTION_TOGGLE_PASSTHROUGH";

    private static final String CHANNEL_ID = "rigcore_core_channel";
    private static final int NOTIF_ID = 2001;

    private static volatile CoreForegroundService instance;

    private AppPrefs prefs;
    private RootShell shell;
    private TelemetryReader telemetryReader;
    private CpuRepository cpuRepo;
    private GpuRepository gpuRepo;
    private OverlayHudController hudController;
    private GameProfileStore profileStore;
    private HyperCoolBridge hyperCoolBridge;
    private GameSessionManager gameSessionManager;
    private GameDrawerController gameDrawerController;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private volatile boolean screenOn = true;
    private volatile HardwareModels.TelemetrySnapshot lastTelemetry;
    private final AtomicBoolean tickInFlight = new AtomicBoolean(false);

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                screenOn = false;
                if (hudController != null) hudController.onScreenStateChanged(false);
                mainHandler.removeCallbacks(tickRunnable);
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                screenOn = true;
                if (hudController != null) hudController.onScreenStateChanged(true);
                scheduleNextTick(250L);
            }
        }
    };

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!screenOn) {
                return;
            }
            boolean needTelemetry = (hudController != null && hudController.isShowing())
                    || (gameDrawerController != null && gameDrawerController.isDrawerOpen())
                    || (gameSessionManager != null && gameSessionManager.getActiveGame() != null);
            boolean needUsageFallback = prefs.isGameSpaceEnabled() && !RigCoreAccessibilityService.isRunning();

            if (!needTelemetry && !needUsageFallback) {
                return;
            }
            if (!tickInFlight.compareAndSet(false, true)) {
                return;
            }
            final int interval = needTelemetry ? prefs.getHudIntervalMs() : 2000;
            worker.execute(() -> {
                try {
                    long now = System.currentTimeMillis();
                    if (needUsageFallback) {
                        String fg = queryForegroundViaUsageStats();
                        if (fg != null && !fg.isEmpty() && gameSessionManager != null) {
                            gameSessionManager.onForegroundPackage(fg, now);
                        }
                    }
                    HardwareModels.TelemetrySnapshot snap = null;
                    if (needTelemetry) {
                        snap = telemetryReader.readSnapshot();
                        lastTelemetry = snap;
                        if (hudController != null && hudController.isShowing()) {
                            hudController.updateTelemetry(snap);
                        }
                        if (gameDrawerController != null && gameDrawerController.isDrawerOpen()) {
                            gameDrawerController.updateTelemetry(snap);
                        }
                        RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
                        if (acc != null) {
                            acc.pushTelemetryToIsland(snap);
                        }
                    }
                    if (gameSessionManager != null) {
                        gameSessionManager.onTick(now, snap != null ? snap.battery : null);
                    }
                } finally {
                    tickInFlight.set(false);
                    if (screenOn) {
                        scheduleNextTick(interval);
                    }
                }
            });
        }
    };

    public static void syncService(Context ctx) {
        AppPrefs p = new AppPrefs(ctx);
        boolean needed = p.isHudEnabled() || p.isGameSpaceEnabled();
        Intent intent = new Intent(ctx, CoreForegroundService.class);
        intent.setAction(ACTION_SYNC);
        if (needed) {
            try {
                ctx.startForegroundService(intent);
            } catch (Exception ignored) {
            }
        } else {
            ctx.stopService(intent);
        }
    }

    public static void dispatchForegroundPackage(String pkg) {
        CoreForegroundService svc = instance;
        if (svc == null || !svc.prefs.isGameSpaceEnabled() || svc.gameSessionManager == null) {
            return;
        }
        svc.worker.execute(() -> {
            svc.gameSessionManager.onForegroundPackage(pkg, System.currentTimeMillis());
            svc.scheduleNextTick(300L);
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = new AppPrefs(this);
        shell = RootShell.getInstance();
        telemetryReader = new TelemetryReader(this, shell);
        cpuRepo = new CpuRepository(shell);
        gpuRepo = new GpuRepository(shell);
        hudController = new OverlayHudController(this, prefs);
        profileStore = new GameProfileStore(new File(getFilesDir(), "gamespace_profiles.json"));
        hyperCoolBridge = new HyperCoolBridge(shell, new File(getFilesDir(), "hypercool_paused_pids.txt"));

        worker.execute(hyperCoolBridge::recoverOrphanedPausedPids);

        gameDrawerController = new GameDrawerController(this, prefs, new GameDrawerController.Actions() {
            @Override
            public void onSelectProfile(String cpuPreset) {
                worker.execute(() -> cpuRepo.applyGlobalProfile(cpuPreset));
            }

            @Override
            public void onSelectRefreshHz(int hz) {
                worker.execute(() -> applyRefreshRateHz(hz));
            }

            @Override
            public void onToggleHud() {
                if (hudController.isShowing()) {
                    hudController.hide();
                } else {
                    hudController.show();
                    scheduleNextTick(200L);
                }
            }

            @Override
            public void onToggleHudPassthrough() {
                hudController.setTouchPassthrough(!prefs.isHudPassthrough());
            }

            @Override
            public void onToggleBypassCharging() {
                worker.execute(() -> {
                    HardwareModels.TelemetrySnapshot snap = lastTelemetry != null ? lastTelemetry : telemetryReader.readSnapshot();
                    if (gameSessionManager != null) {
                        gameSessionManager.toggleManualBypassCharging(snap != null ? snap.battery : null);
                    }
                });
            }

            @Override
            public void onClearRam() {
                worker.execute(() -> clearBackgroundRam());
            }
        });

        gameSessionManager = new GameSessionManager(new GameSessionManager.Hooks() {
            @Override
            public GameModels.GameProfile findProfile(String pkg) {
                return prefs.isGameSpaceEnabled() ? profileStore.findByPackage(pkg) : null;
            }

            @Override
            public GameModels.NormalStateSnapshot captureNormalSnapshot() {
                cpuRepo.readClusters();
                int curPeakHz = readCurrentPeakRefreshHz();
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                boolean dndWasOn = nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
                return new GameModels.NormalStateSnapshot(prefs.isHudEnabled(), curPeakHz, dndWasOn);
            }

            @Override
            public void pauseHyperCool() {
                hyperCoolBridge.pauseWatchers();
            }

            @Override
            public void resumeHyperCool() {
                hyperCoolBridge.resumeWatchers();
            }

            @Override
            public void applyGameProfile(GameModels.GameProfile profile) {
                if (profile.clearRam) {
                    clearBackgroundRam();
                }
                if (profile.perfPreset == GameModels.PerfPreset.MAX) {
                    cpuRepo.applyGlobalProfile(io.github.adekbat307.rigcore.hardware.CpuParser.PRESET_MAX);
                } else if (profile.perfPreset == GameModels.PerfPreset.BALANCE) {
                    cpuRepo.applyGlobalProfile(io.github.adekbat307.rigcore.hardware.CpuParser.PRESET_BALANCE);
                }
                if (profile.perfPreset == GameModels.PerfPreset.CUSTOM) {
                    if (profile.gpuMode == GameModels.GpuMode.CEILING_OPP && profile.customGpuOpp >= 0) {
                        gpuRepo.setDynamicBounds(profile.customGpuOpp, gpuRepo.getMaxOppIndex());
                    } else if (profile.gpuMode == GameModels.GpuMode.FIXED_OPP && profile.customGpuOpp >= 0) {
                        gpuRepo.setFixedOpp(profile.customGpuOpp);
                    }
                }
                if (profile.refreshRateHz > 0) {
                    applyRefreshRateHz(profile.refreshRateHz);
                }
                if (profile.dnd) {
                    setDndEnabled(true);
                }
            }

            @Override
            public void restoreNormalSnapshot(GameModels.NormalStateSnapshot snapshot) {
                GameModels.GameProfile exited = gameSessionManager != null ? gameSessionManager.getActiveGame() : null;
                if (exited == null || exited.perfPreset != GameModels.PerfPreset.STOCK) {
                    cpuRepo.restoreStock();
                }
                if (exited == null || exited.gpuMode != GameModels.GpuMode.AUTO) {
                    gpuRepo.resetAuto();
                }
                if (exited != null && exited.refreshRateHz > 0) {
                    if (snapshot.previousPeakRefreshHz > 0) {
                        applyRefreshRateHz(snapshot.previousPeakRefreshHz);
                    } else if (shell.isRootAvailable()) {
                        shell.exec("settings delete system peak_refresh_rate; settings delete system min_refresh_rate", 2000L);
                    }
                }
                if (!snapshot.dndWasEnabled && (exited == null || exited.dnd)) {
                    setDndEnabled(false);
                }
            }

            @Override
            public void setHudActive(boolean active) {
                if (active) {
                    hudController.show();
                    scheduleNextTick(200L);
                } else {
                    hudController.hide();
                }
            }

            @Override
            public void setDrawerVisible(boolean visible, GameModels.GameProfile profile) {
                if (visible) {
                    gameDrawerController.showHandle(profile, hyperCoolBridge.isPaused());
                } else {
                    gameDrawerController.hideAll();
                }
            }

            @Override
            public void setBypassCharging(boolean enabled) {
                applyBypassChargingNode(enabled);
            }
        });

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm == null || pm.isInteractive();

        IntentFilter screenFilter = new IntentFilter();
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, screenFilter);

        ensureNotificationChannel();
        startForegroundSafe();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_SYNC;
        if (ACTION_TOGGLE_HUD.equals(action)) {
            prefs.setHudEnabled(!prefs.isHudEnabled());
        } else if (ACTION_TOGGLE_PASSTHROUGH.equals(action)) {
            hudController.setTouchPassthrough(!prefs.isHudPassthrough());
        }

        if (prefs.isHudEnabled()) {
            hudController.show();
            hudController.applySettings();
        } else if (gameSessionManager.getActiveGame() == null) {
            hudController.hide();
        }

        if (!prefs.isHudEnabled() && !prefs.isGameSpaceEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        updateNotification();
        scheduleNextTick(200L);
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (hudController != null) {
            hudController.onConfigurationChanged();
        }
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacks(tickRunnable);
        try {
            unregisterReceiver(screenReceiver);
        } catch (Exception ignored) {
        }
        if (hudController != null) {
            hudController.hide();
        }
        if (gameDrawerController != null) {
            gameDrawerController.hideAll();
        }
        final GameSessionManager gsm = gameSessionManager;
        worker.shutdownNow();
        if (gsm != null) {
            new Thread(gsm::forceExitAll, "rigcore-shutdown-cleanup").start();
        }
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void scheduleNextTick(long delayMs) {
        mainHandler.removeCallbacks(tickRunnable);
        if (screenOn) {
            mainHandler.postDelayed(tickRunnable, delayMs);
        }
    }

    private void startForegroundSafe() {
        Notification notif = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification());
        }
    }

    private void ensureNotificationChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                "Служба RigCore",
                NotificationManager.IMPORTANCE_MIN
        );
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent hudIntent = new Intent(this, CoreForegroundService.class).setAction(ACTION_TOGGLE_HUD);
        PendingIntent hudPi = PendingIntent.getService(
                this, 1, hudIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent passIntent = new Intent(this, CoreForegroundService.class).setAction(ACTION_TOGGLE_PASSTHROUGH);
        PendingIntent passPi = PendingIntent.getService(
                this, 2, passIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String subtitle = (prefs.isHudEnabled() ? "HUD активен" : "HUD скрыт")
                + (prefs.isGameSpaceEnabled() ? " · Game Space" : "");

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_dashboard)
                .setContentTitle("RigCore 0.1-beta")
                .setContentText(subtitle)
                .setOngoing(true)
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(null, prefs.isHudEnabled() ? "Скрыть HUD" : "Показать HUD", hudPi).build())
                .addAction(new Notification.Action.Builder(null, prefs.isHudPassthrough() ? "Разблок. HUD" : "Сквозной HUD", passPi).build())
                .build();
    }

    private int readCurrentPeakRefreshHz() {
        if (!shell.isRootAvailable()) return 0;
        ShellExecutor.ExecResult r = shell.exec("settings get system peak_refresh_rate", 1500L);
        if (!r.isSuccess()) return 0;
        try {
            return Math.round(Float.parseFloat(r.stdout.trim()));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void applyRefreshRateHz(int hz) {
        if (!shell.isRootAvailable() || hz < 30 || hz > 144) return;
        shell.exec(
                "settings put system peak_refresh_rate " + hz + ".0; settings put system min_refresh_rate " + hz + ".0; settings put system user_refresh_rate " + hz,
                2000L
        );
    }

    private void applyBypassChargingNode(boolean suspendInput) {
        if (!shell.isRootAvailable()) return;
        int val = suspendInput ? 1 : 0;
        shell.exec(
                "if [ -w /sys/class/power_supply/battery/input_suspend ]; then echo " + val + " > /sys/class/power_supply/battery/input_suspend; fi",
                2000L
        );
    }

    private void setDndEnabled(boolean enabled) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(enabled
                        ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        : NotificationManager.INTERRUPTION_FILTER_ALL);
            }
        } catch (Exception ignored) {
        }
    }

    private void clearBackgroundRam() {
        if (shell.isRootAvailable()) {
            shell.exec("am kill-all 2>/dev/null; sync; echo 3 > /proc/sys/vm/drop_caches 2>/dev/null", 2500L);
        }
    }

    private String queryForegroundViaUsageStats() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            if (usm == null) return "";
            long end = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(end - 5000L, end);
            if (events == null) return "";
            UsageEvents.Event ev = new UsageEvents.Event();
            String lastPkg = "";
            while (events.hasNextEvent()) {
                events.getNextEvent(ev);
                if (ev.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED && ev.getPackageName() != null) {
                    lastPkg = ev.getPackageName();
                }
            }
            return lastPkg;
        } catch (Exception ignored) {
            return "";
        }
    }
}
