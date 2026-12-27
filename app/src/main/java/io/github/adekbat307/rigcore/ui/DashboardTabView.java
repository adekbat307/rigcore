package io.github.adekbat307.rigcore.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.PermissionHelper;
import io.github.adekbat307.rigcore.core.PresetCatalog;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.gamespace.GameProfileStore;
import io.github.adekbat307.rigcore.gamespace.RigCoreAccessibilityService;
import io.github.adekbat307.rigcore.hardware.CpuParser;
import io.github.adekbat307.rigcore.hardware.CpuRepository;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.SystemTweaksEngine;
import io.github.adekbat307.rigcore.hardware.ThermalControlEngine;
import io.github.adekbat307.rigcore.hardware.ThermalStressEngine;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

public final class DashboardTabView {

    public interface HostCallbacks {
        void onRootRechecked(boolean rootAvailable);
        void onNavigateToModules();
        void onThermalProfileApplied(ThermalControlEngine.ThermalProfile profile);
    }

    private static final int[] HZ_OPTIONS = {30, 60, 90, 120};

    private final Context ctx;
    private final AppPrefs prefs;
    private final ThemeTokens.Palette p;
    private final ExecutorService executor;
    private final HostCallbacks callbacks;

    private final ScrollView rootScroll;
    private LinearLayout tilesContainer;
    private LinearLayout gaugeCard;
    private PerformanceGaugeView gaugeView;
    private UiComponents.MetricTile fpsTile;
    private UiComponents.MetricTile tempTile;
    private UiComponents.MetricTile cpuTile;
    private UiComponents.MetricTile gpuRamTile;
    private UiComponents.TelemetryGraphView graphView;
    private UiComponents.SegmentedBar profileBar;
    private UiComponents.SegmentedBar refreshBar;
    private TextView ramCleanResultView;
    private LinearLayout phonePresetsContainer;
    private TextView phonePresetStatusView;
    private volatile HardwareModels.TelemetrySnapshot latestSnapshot;
    private UiComponents.SwitchRow islandRow;
    private UiComponents.SwitchRow hudRow;
    private UiComponents.SwitchRow gameRow;
    private TextView rootStatusBanner;

    private boolean bindingSwitches = false;
    private boolean userPickedRefresh = false;

    public DashboardTabView(
            Context ctx,
            AppPrefs prefs,
            ThemeTokens.Palette palette,
            ExecutorService executor,
            HostCallbacks callbacks) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.p = palette;
        this.executor = executor;
        this.callbacks = callbacks;

        this.rootScroll = new ScrollView(ctx);
        this.rootScroll.setFillViewport(true);
        buildContent();
    }

    public ScrollView getView() {
        return rootScroll;
    }

    public void refreshState() {
        bindingSwitches = true;
        boolean rootOk = RootShell.getInstance().peekRootAvailable();
        rootStatusBanner.setText(rootOk
                ? "Root активен (текущая сессия temp root) · Пакетная телеметрия"
                : "Нет Root · Режим чтения Android SDK (активируйте temp root и нажмите «Перепроверить»)");

        islandRow.toggle.setChecked(prefs.isIslandEnabled());
        String hyperLabel = AppPrefs.HYPER_MODE_AUTO_YIELD.equals(prefs.getIslandHyperMode())
                ? "Уступать HyperIsland"
                : (AppPrefs.HYPER_MODE_SUPPRESS_HYPER.equals(prefs.getIslandHyperMode()) ? "Подавить HyperIsland" : "Всегда включён");
        islandRow.subtitleView.setText(hyperLabel);

        hudRow.toggle.setChecked(prefs.isHudEnabled());
        hudRow.subtitleView.setText(prefs.isHudPassthrough() ? "FPS + Темп · Сквозные касания" : "FPS + Темп · Перетаскиваемый");

        GameProfileStore store = new GameProfileStore(new File(ctx.getFilesDir(), "gamespace_profiles.json"));
        int count = store.loadAll().size();
        gameRow.toggle.setChecked(prefs.isGameSpaceEnabled());
        gameRow.subtitleView.setText("Добавлено игр: " + count + " · Пауза HyperCool в играх");
        applyDashboardViewMode();
        bindingSwitches = false;
    }

    public void updateTelemetry(HardwareModels.TelemetrySnapshot snap) {
        if (snap == null) return;
        this.latestSnapshot = snap;
        fpsTile.valueView.setText(snap.fps.fps > 0 ? (snap.fps.fps + " FPS") : "— FPS");
        fpsTile.subView.setText(snap.fps.source + " · " + snap.refreshRateHz + " Hz");

        tempTile.valueView.setText(String.format(Locale.US, "%.1f°C", snap.battery.batteryTempC));
        tempTile.subView.setText(String.format(
                Locale.US,
                "CPU %.0f°C · %+.1f W · %d%%",
                snap.battery.cpuPeakTempC,
                snap.battery.watts,
                snap.battery.levelPct
        ));
        tempTile.valueView.setTextColor(snap.battery.batteryTempC >= 45f
                ? p.danger
                : (snap.battery.batteryTempC >= 41f ? p.warn : p.textPrimary));

        cpuTile.valueView.setText(snap.cpuLoadPct + "%");
        cpuTile.subView.setText(snap.cpuPeakMhz > 0 ? ("Пик " + snap.cpuPeakMhz + " MHz") : "Ожидание Root");

        gpuRamTile.valueView.setText(snap.gpuFreqMhz > 0 ? (snap.gpuFreqMhz + " MHz") : String.format(Locale.US, "%.1f ГБ", snap.ramAvailMb / 1024.0));
        gpuRamTile.subView.setText(String.format(
                Locale.US,
                "GPU %d%% · ОЗУ %.1f/%.0f ГБ",
                snap.gpuLoadPct,
                snap.ramAvailMb / 1024.0,
                snap.ramTotalMb / 1024.0
        ));

        if (gaugeView != null) {
            gaugeView.updateSnapshot(snap);
        }
        graphView.pushSample(snap.cpuLoadPct, snap.gpuLoadPct);

        if (!userPickedRefresh && refreshBar != null) {
            for (int i = 0; i < HZ_OPTIONS.length; i++) {
                if (Math.abs(snap.refreshRateHz - HZ_OPTIONS[i]) <= 5) {
                    refreshBar.setSelected(i);
                    break;
                }
            }
        }
    }

    private void applyDashboardViewMode() {
        boolean gauge = prefs.isDashboardGaugeMode();
        if (tilesContainer != null) {
            tilesContainer.setVisibility(gauge ? View.GONE : View.VISIBLE);
        }
        if (gaugeCard != null) {
            gaugeCard.setVisibility(gauge ? View.VISIBLE : View.GONE);
        }
    }

    private void buildContent() {
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        content.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 20));

        // Root status strip + recheck button
        LinearLayout rootRow = new LinearLayout(ctx);
        rootRow.setOrientation(LinearLayout.HORIZONTAL);
        rootRow.setGravity(Gravity.CENTER_VERTICAL);
        rootRow.setPadding(ThemeTokens.dp(ctx, 12), ThemeTokens.dp(ctx, 10), ThemeTokens.dp(ctx, 10), ThemeTokens.dp(ctx, 10));
        rootRow.setBackground(UiComponents.makeStyledDrawable(ctx, p.surface, p.border, p.style.borderWidthDp, p.style.cardRadiusDp));

        rootStatusBanner = new TextView(ctx);
        rootStatusBanner.setTextColor(p.textSecondary);
        rootStatusBanner.setTextSize(12f);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rLp.rightMargin = ThemeTokens.dp(ctx, 8);
        rootRow.addView(rootStatusBanner, rLp);

        TextView recheckBtn = UiComponents.makeButton(ctx, p, "Перепроверить", false, v -> {
            executor.execute(() -> {
                boolean ok = RootShell.getInstance().recheckRoot();
                rootScroll.post(() -> {
                    refreshState();
                    if (callbacks != null) callbacks.onRootRechecked(ok);
                    Toast.makeText(ctx, ok ? "Root подтверждён" : "Root недоступен", Toast.LENGTH_SHORT).show();
                });
            });
        });
        rootRow.addView(recheckBtn);
        content.addView(rootRow);

        content.addView(UiComponents.makeSectionTitle(ctx, p, "Телеметрия в реальном времени"));

        // Mode switcher: Tiles vs Xiaomi-style Needle Tachometer
        UiComponents.SegmentedBar viewModeBar = new UiComponents.SegmentedBar(
                ctx, p,
                new String[]{"Плитки", "Режим Стрелка"},
                prefs.isDashboardGaugeMode() ? 1 : 0,
                idx -> {
                    prefs.setDashboardGaugeMode(idx == 1);
                    applyDashboardViewMode();
                }
        );
        LinearLayout.LayoutParams vmLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vmLp.bottomMargin = ThemeTokens.dp(ctx, 10);
        content.addView(viewModeBar.root, vmLp);

        // Mode A: 2x2 Metric Grid
        int gap = ThemeTokens.dp(ctx, 10);
        tilesContainer = new LinearLayout(ctx);
        tilesContainer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        fpsTile = new UiComponents.MetricTile(ctx, p, "Частота кадров", "— FPS", "FPSGO · — Hz");
        tempTile = new UiComponents.MetricTile(ctx, p, "Температура и питание", "—°C", "— W · —%");
        LinearLayout.LayoutParams tileLeft = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tileLeft.rightMargin = gap;
        row1.addView(fpsTile.root, tileLeft);
        row1.addView(tempTile.root, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tilesContainer.addView(row1);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = gap;
        cpuTile = new UiComponents.MetricTile(ctx, p, "Нагрузка CPU", "—%", "Пик — MHz");
        gpuRamTile = new UiComponents.MetricTile(ctx, p, "GPU и память", "— MHz", "ОЗУ — ГБ");
        LinearLayout.LayoutParams tileLeft2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tileLeft2.rightMargin = gap;
        row2.addView(cpuTile.root, tileLeft2);
        row2.addView(gpuRamTile.root, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tilesContainer.addView(row2, r2Lp);
        content.addView(tilesContainer);

        // Mode B: Xiaomi-style Analog Needle Gauge
        gaugeCard = UiComponents.makeSurfaceSection(ctx, p);
        gaugeView = new PerformanceGaugeView(ctx, p);
        gaugeCard.addView(gaugeView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 290)));
        content.addView(gaugeCard);

        // Live Graph container
        LinearLayout graphBox = UiComponents.makeSurfaceSection(ctx, p);
        LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gbLp.topMargin = gap;
        graphView = new UiComponents.TelemetryGraphView(ctx, p);
        graphBox.addView(graphView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 96)));
        content.addView(graphBox, gbLp);

        // 1-Tap Phone Tuning Presets (Encore / PerfMTK / KTSR inspired)
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Шаблоны настройки телефона (1 тап)"));
        LinearLayout presetBox = UiComponents.makeSurfaceSection(ctx, p);
        phonePresetStatusView = new TextView(ctx);
        phonePresetStatusView.setTextColor(p.textSecondary);
        phonePresetStatusView.setTextSize(11f);
        phonePresetStatusView.setTypeface(ThemeTokens.monoFont(ctx, false));
        phonePresetStatusView.setText("Активный шаблон: " + PresetCatalog.phonePresetById(prefs.getActivePhonePresetId()).name);
        phonePresetStatusView.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 8));
        presetBox.addView(phonePresetStatusView);

        phonePresetsContainer = new LinearLayout(ctx);
        phonePresetsContainer.setOrientation(LinearLayout.VERTICAL);
        renderPhonePresetCards();
        presetBox.addView(phonePresetsContainer);
        content.addView(presetBox);

        // Global CPU profile
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Профиль CPU (текущая сессия)"));
        profileBar = new UiComponents.SegmentedBar(ctx, p, new String[]{"Эконом", "Баланс", "Максимум"}, 1, idx -> {
            String preset = idx == 0 ? CpuParser.PRESET_ECONOMY
                    : (idx == 2 ? CpuParser.PRESET_MAX : CpuParser.PRESET_BALANCE);
            executor.execute(() -> {
                boolean ok = new CpuRepository(RootShell.getInstance()).applyGlobalProfile(preset);
                rootScroll.post(() -> Toast.makeText(
                        ctx,
                        ok ? "Профиль CPU применён (GPU в Авто)" : "Требуется Root для смены профиля CPU",
                        Toast.LENGTH_SHORT
                ).show());
            });
        });
        content.addView(profileBar.root);

        // Display Refresh Rate + 1-tap RAM cleanup
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Экран и память"));
        LinearLayout quickBox = UiComponents.makeSurfaceSection(ctx, p);

        TextView hzTitle = new TextView(ctx);
        hzTitle.setText("Частота экрана (текущая сессия)");
        hzTitle.setTextColor(p.textSecondary);
        hzTitle.setTextSize(12f);
        hzTitle.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        quickBox.addView(hzTitle);

        refreshBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"30 Гц", "60 Гц", "90 Гц", "120 Гц"}, 3, idx -> {
            userPickedRefresh = true;
            int targetHz = HZ_OPTIONS[idx];
            executor.execute(() -> {
                boolean ok = ThermalStressEngine.setDisplayRefreshRate(RootShell.getInstance(), targetHz);
                rootScroll.post(() -> Toast.makeText(
                        ctx,
                        ok ? "Частота экрана: " + targetHz + " Гц" : "Требуется Root для смены Гц",
                        Toast.LENGTH_SHORT
                ).show());
            });
        });
        quickBox.addView(refreshBar.root);

        quickBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        LinearLayout ramRow = new LinearLayout(ctx);
        ramRow.setOrientation(LinearLayout.HORIZONTAL);
        ramRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout ramTextCol = new LinearLayout(ctx);
        ramTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView ramTitle = new TextView(ctx);
        ramTitle.setText("Очистка кэша и фоновой RAM");
        ramTitle.setTextColor(p.textPrimary);
        ramTitle.setTextSize(14f);
        ramTextCol.addView(ramTitle);

        ramCleanResultView = new TextView(ctx);
        ramCleanResultView.setText("drop_caches + закрытие фоновых процессов");
        ramCleanResultView.setTextColor(p.textSecondary);
        ramCleanResultView.setTextSize(11f);
        ramCleanResultView.setTypeface(Typeface.MONOSPACE);
        ramTextCol.addView(ramCleanResultView);

        LinearLayout.LayoutParams ramTextLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ramTextLp.rightMargin = ThemeTokens.dp(ctx, 8);
        ramRow.addView(ramTextCol, ramTextLp);

        TextView cleanBtn = UiComponents.makeButton(ctx, p, "Очистить RAM", true, v -> {
            v.setEnabled(false);
            ramCleanResultView.setText("Очистка...");
            executor.execute(() -> {
                ThermalStressEngine.RamCleanResult res = ThermalStressEngine.clearRam(RootShell.getInstance());
                rootScroll.post(() -> {
                    v.setEnabled(true);
                    ramCleanResultView.setText(res.message);
                    ramCleanResultView.setTextColor(res.success ? p.ok : p.warn);
                    Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show();
                });
            });
        });
        ramRow.addView(cleanBtn);
        quickBox.addView(ramRow);
        content.addView(quickBox);

        // Quick Module Switches
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Быстрые переключатели"));
        LinearLayout modBox = UiComponents.makeSurfaceSection(ctx, p);

        islandRow = UiComponents.makeSwitchRow(ctx, p, "SmartIsland", "Уступать HyperIsland", prefs.isIslandEnabled());
        islandRow.toggle.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            if (checked && !PermissionHelper.isAccessibilityEnabled(ctx)) {
                bindingSwitches = true;
                btn.setChecked(false);
                bindingSwitches = false;
                Toast.makeText(ctx, "Включите спецвозможности во вкладке «Модули» для SmartIsland", Toast.LENGTH_LONG).show();
                if (callbacks != null) callbacks.onNavigateToModules();
                return;
            }
            prefs.setIslandEnabled(checked);
            RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
            if (acc != null) {
                acc.reloadIslandSettings();
            }
        });
        modBox.addView(islandRow.root);
        modBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        hudRow = UiComponents.makeSwitchRow(ctx, p, "Оверлей HUD", "FPS + Температура", prefs.isHudEnabled());
        hudRow.toggle.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            if (checked && !android.provider.Settings.canDrawOverlays(ctx)) {
                bindingSwitches = true;
                btn.setChecked(false);
                bindingSwitches = false;
                Toast.makeText(ctx, "Нужно разрешение «Поверх других окон»", Toast.LENGTH_SHORT).show();
                PermissionHelper.openOverlaySettings(ctx);
                return;
            }
            prefs.setHudEnabled(checked);
            CoreForegroundService.syncService(ctx);
        });
        modBox.addView(hudRow.root);
        modBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        gameRow = UiComponents.makeSwitchRow(ctx, p, "Game Space", "Игровые профили", prefs.isGameSpaceEnabled());
        gameRow.toggle.setOnCheckedChangeListener((btn, checked) -> {
            if (bindingSwitches) return;
            prefs.setGameSpaceEnabled(checked);
            CoreForegroundService.syncService(ctx);
        });
        modBox.addView(gameRow.root);

        content.addView(modBox);
        rootScroll.addView(content);
        refreshState();
    }

    private void renderPhonePresetCards() {
        if (phonePresetsContainer == null) return;
        phonePresetsContainer.removeAllViews();
        String activeId = prefs.getActivePhonePresetId();
        List<PresetCatalog.PhonePreset> presets = PresetCatalog.allPhonePresets();
        int gap = ThemeTokens.dp(ctx, 6);

        for (int i = 0; i < presets.size(); i++) {
            PresetCatalog.PhonePreset pp = presets.get(i);
            boolean active = pp.id.equals(activeId);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(ThemeTokens.dp(ctx, 50));
            int hp = ThemeTokens.dp(ctx, 11);
            int vp = ThemeTokens.dp(ctx, 8);
            row.setPadding(hp, vp, hp, vp);
            row.setBackground(UiComponents.makeStyledDrawable(
                    ctx,
                    active ? p.accentMuted : p.surfaceElevated,
                    active ? p.accent : p.border,
                    active ? 1 : p.style.borderWidthDp,
                    p.style.controlRadiusDp
            ));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(ctx);
            title.setText(pp.name);
            title.setTextColor(p.textPrimary);
            title.setTextSize(13f);
            title.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            col.addView(title);

            TextView sub = new TextView(ctx);
            sub.setText(pp.summary);
            sub.setTextColor(p.textSecondary);
            sub.setTextSize(10.5f);
            sub.setTypeface(ThemeTokens.monoFont(ctx, false));
            col.addView(sub);
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = new TextView(ctx);
            badge.setText(active ? "АКТИВЕН" : (pp.refreshRateHz + "Hz"));
            badge.setTextColor(active ? p.accent : p.textMuted);
            badge.setTextSize(10f);
            badge.setTypeface(ThemeTokens.monoFont(ctx, true));
            badge.setPadding(ThemeTokens.dp(ctx, 6), 0, 0, 0);
            row.addView(badge);

            row.setOnClickListener(v -> {
                phonePresetStatusView.setText("Применение: " + pp.name + "...");
                HardwareModels.BatteryThermalStatus bat = latestSnapshot != null ? latestSnapshot.battery : null;
                executor.execute(() -> {
                    SystemTweaksEngine.PresetApplyResult res = SystemTweaksEngine.applyPhonePreset(
                            RootShell.getInstance(), pp, bat
                    );
                    rootScroll.post(() -> {
                        if (res.success) {
                            prefs.setActivePhonePresetId(pp.id);
                            if (callbacks != null) {
                                callbacks.onThermalProfileApplied(res.appliedThermal);
                            }
                        }
                        phonePresetStatusView.setText(res.summary);
                        phonePresetStatusView.setTextColor(res.success ? p.ok : p.warn);
                        renderPhonePresetCards();
                        Toast.makeText(ctx, res.summary, Toast.LENGTH_LONG).show();
                    });
                });
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < presets.size() - 1) lp.bottomMargin = gap;
            phonePresetsContainer.addView(row, lp);
        }
    }
}
