package io.github.adekbat307.rigcore.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.adekbat307.rigcore.R;
import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.core.ThemeCatalog;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.gamespace.RigCoreAccessibilityService;
import io.github.adekbat307.rigcore.gamespace.HyperCoolBridge;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.TelemetryReader;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private AppPrefs prefs;
    private ThemeTokens.Palette palette;
    private TelemetryReader telemetryReader;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private FrameLayout contentHost;
    private TextView rootPill;
    private LinearLayout[] navItems;
    private ImageView[] navIcons;
    private TextView[] navLabels;

    private DashboardTabView dashboardTab;
    private HardwareTabView hardwareTab;
    private GameSpaceTabView gameSpaceTab;
    private ModulesTabView modulesTab;

    private int currentTab = 0;

    private final Runnable liveTick = new Runnable() {
        @Override
        public void run() {
            executor.execute(() -> {
                HardwareModels.TelemetrySnapshot snap = telemetryReader.readSnapshot();
                mainHandler.post(() -> {
                    if (dashboardTab != null) {
                        dashboardTab.updateTelemetry(snap);
                    }
                    if (hardwareTab != null) {
                        hardwareTab.updateTelemetry(snap);
                    }
                    updateRootPill(snap != null && snap.rootBacked);
                });
            });
            mainHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new AppPrefs(this);
        setTheme(prefs.isDarkTheme() ? R.style.Theme_RigCore : R.style.Theme_RigCore_Light);
        super.onCreate(savedInstanceState);
        palette = ThemeTokens.Palette.forPrefs(prefs);
        telemetryReader = new TelemetryReader(this, RootShell.getInstance());

        // Async root probe + crash-safe recovery of any orphaned HyperCool paused PIDs (never block UI thread)
        executor.execute(() -> {
            boolean rootOk = RootShell.getInstance().recheckRoot();
            new HyperCoolBridge(
                    RootShell.getInstance(),
                    new File(getFilesDir(), "hypercool_paused_pids.txt")
            ).recoverOrphanedPausedPids();
            mainHandler.post(() -> {
                updateRootPill(rootOk);
                if (dashboardTab != null) dashboardTab.refreshState();
                if (modulesTab != null) modulesTab.refreshPermissions();
                if (currentTab == 1 && hardwareTab != null) hardwareTab.reloadActiveSubTab();
            });
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.bg);

        root.addView(buildTopBar());

        contentHost = new FrameLayout(this);
        root.addView(contentHost, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        View navDivider = new View(this);
        navDivider.setBackgroundColor(palette.border);
        root.addView(navDivider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, ThemeTokens.dp(this, 1))));

        root.addView(buildBottomNavBar());

        dashboardTab = new DashboardTabView(this, prefs, palette, executor, new DashboardTabView.HostCallbacks() {
            @Override
            public void onRootRechecked(boolean rootAvailable) {
                updateRootPill(rootAvailable);
                if (modulesTab != null) modulesTab.refreshPermissions();
            }

            @Override
            public void onNavigateToModules() {
                selectTab(3);
            }
        });
        hardwareTab = new HardwareTabView(this, palette, executor);
        gameSpaceTab = new GameSpaceTabView(this, prefs, palette, executor);
        modulesTab = new ModulesTabView(this, prefs, palette, executor, this::recreate);

        contentHost.addView(dashboardTab.getView());
        contentHost.addView(hardwareTab.getView());
        contentHost.addView(gameSpaceTab.getView());
        contentHost.addView(modulesTab.getView());

        setContentView(root);
        ThemeTokens.applyEdgeToEdge(this, root);
        selectTab(savedInstanceState != null ? savedInstanceState.getInt("tab", 0) : 0);
        CoreForegroundService.syncService(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dashboardTab != null) dashboardTab.refreshState();
        if (modulesTab != null) modulesTab.refreshPermissions();
        mainHandler.removeCallbacks(liveTick);
        mainHandler.post(liveTick);
    }

    @Override
    protected void onPause() {
        mainHandler.removeCallbacks(liveTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(liveTick);
        if (hardwareTab != null) {
            hardwareTab.cleanup();
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int hp = ThemeTokens.dp(this, 16);
        int vp = ThemeTokens.dp(this, 12);
        bar.setPadding(hp, vp, hp, vp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("RIGCORE");
        title.setTextColor(palette.textPrimary);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.06f);
        titleCol.addView(title);

        TextView ver = new TextView(this);
        ver.setText("2.1 · " + palette.displayName);
        ver.setTextColor(palette.textMuted);
        ver.setTextSize(10f);
        ver.setTypeface(Typeface.MONOSPACE);
        titleCol.addView(ver);

        bar.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        rootPill = new TextView(this);
        rootPill.setText("ROOT ?");
        rootPill.setTextSize(11f);
        rootPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        rootPill.setTextColor(palette.textSecondary);
        int rpH = ThemeTokens.dp(this, 10);
        int rpV = ThemeTokens.dp(this, 5);
        rootPill.setPadding(rpH, rpV, rpH, rpV);
        rootPill.setBackground(UiComponents.makeBorderedDrawable(this, palette.surface, palette.border, palette.style.controlRadiusDp));
        bar.addView(rootPill);

        ImageView themeBtn = new ImageView(this);
        themeBtn.setImageResource(R.drawable.ic_theme);
        themeBtn.setColorFilter(palette.accent);
        int size = ThemeTokens.dp(this, 44);
        int pad = ThemeTokens.dp(this, 10);
        themeBtn.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(size, size);
        tlp.leftMargin = ThemeTokens.dp(this, 6);
        themeBtn.setLayoutParams(tlp);
        themeBtn.setOnClickListener(v -> {
            ThemeCatalog.ThemeSpec next = ThemeCatalog.nextAfter(prefs.getThemeId());
            prefs.setThemeId(next.id);
            RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
            if (acc != null) {
                acc.reloadIslandSettings();
            }
            CoreForegroundService.syncService(this);
            Toast.makeText(this, "Тема: " + next.displayName, Toast.LENGTH_SHORT).show();
            recreate();
        });
        bar.addView(themeBtn);
        return bar;
    }

    private View buildBottomNavBar() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(palette.surface);
        nav.setMinimumHeight(ThemeTokens.dp(this, 60));

        String[] titles = {"Обзор", "Железо", "Игры", "Модули"};
        int[] icons = {R.drawable.ic_dashboard, R.drawable.ic_cpu, R.drawable.ic_gamepad, R.drawable.ic_modules};
        navItems = new LinearLayout[4];
        navIcons = new ImageView[4];
        navLabels = new TextView[4];

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(ThemeTokens.dp(this, 56));
            tab.setPadding(0, ThemeTokens.dp(this, 8), 0, ThemeTokens.dp(this, 8));

            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            tab.addView(iv, new LinearLayout.LayoutParams(ThemeTokens.dp(this, 22), ThemeTokens.dp(this, 22)));

            TextView lbl = new TextView(this);
            lbl.setText(titles[i]);
            lbl.setTextSize(11f);
            lbl.setPadding(0, ThemeTokens.dp(this, 3), 0, 0);
            tab.addView(lbl);

            tab.setOnClickListener(v -> selectTab(idx));
            navItems[i] = tab;
            navIcons[i] = iv;
            navLabels[i] = lbl;
            nav.addView(tab, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    private void selectTab(int index) {
        currentTab = Math.max(0, Math.min(3, index));
        dashboardTab.getView().setVisibility(currentTab == 0 ? View.VISIBLE : View.GONE);
        hardwareTab.getView().setVisibility(currentTab == 1 ? View.VISIBLE : View.GONE);
        gameSpaceTab.getView().setVisibility(currentTab == 2 ? View.VISIBLE : View.GONE);
        modulesTab.getView().setVisibility(currentTab == 3 ? View.VISIBLE : View.GONE);

        for (int i = 0; i < 4; i++) {
            boolean active = (i == currentTab);
            int color = active ? palette.accent : palette.textSecondary;
            navIcons[i].setColorFilter(color);
            navLabels[i].setTextColor(color);
            navLabels[i].setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }

        if (currentTab == 0) {
            dashboardTab.refreshState();
        } else if (currentTab == 1) {
            hardwareTab.reloadActiveSubTab();
        } else if (currentTab == 2) {
            gameSpaceTab.reloadGames();
        } else {
            modulesTab.refreshPermissions();
        }
    }

    private void updateRootPill(boolean rootOk) {
        if (rootPill == null) return;
        rootPill.setText(rootOk ? "ROOT ON" : "NO ROOT");
        rootPill.setTextColor(rootOk ? palette.ok : palette.warn);
        rootPill.setBackground(UiComponents.makeBorderedDrawable(
                this,
                rootOk ? palette.surface : palette.accentMuted,
                rootOk ? palette.ok : palette.warn,
                palette.style.controlRadiusDp
        ));
    }
}
