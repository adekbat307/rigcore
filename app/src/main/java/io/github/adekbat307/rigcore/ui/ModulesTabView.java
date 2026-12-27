package io.github.adekbat307.rigcore.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.PermissionHelper;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.core.ThemeCatalog;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.gamespace.RigCoreAccessibilityService;
import io.github.adekbat307.rigcore.island.SmartIslandOverlayController;
import io.github.adekbat307.rigcore.launcher.LauncherFilter;
import io.github.adekbat307.rigcore.launcher.MinimalLauncherActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

public final class ModulesTabView {

    public interface ThemeCallback {
        void onThemeChanged();
    }

    private final Context ctx;
    private final AppPrefs prefs;
    private final ThemeTokens.Palette p;
    private final ExecutorService executor;
    private final ThemeCallback themeCallback;

    private final ScrollView rootScroll;
    private LinearLayout permListBox;
    private TextView launcherStatusView;
    private TextView islandDiagBanner;
    private TextView blockedAppsBtn;
    private boolean bindingIslandSwitch = false;

    public ModulesTabView(
            Context ctx,
            AppPrefs prefs,
            ThemeTokens.Palette palette,
            ExecutorService executor,
            ThemeCallback themeCallback) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.p = palette;
        this.executor = executor;
        this.themeCallback = themeCallback;

        this.rootScroll = new ScrollView(ctx);
        this.rootScroll.setFillViewport(true);
        buildContent();
    }

    public View getView() {
        return rootScroll;
    }

    public void refreshPermissions() {
        if (permListBox == null) return;
        PermissionHelper.Status st = PermissionHelper.inspect(ctx, RootShell.getInstance());
        permListBox.removeAllViews();
        addPermRow(permListBox, "Root (su)", st.root, null);
        addPermRow(permListBox, "Поверх других окон (HUD / Шторка)", st.overlay, () -> PermissionHelper.openOverlaySettings(ctx));
        addPermRow(permListBox, "Спецвозможности (SmartIsland / Игры)", st.accessibility, () -> PermissionHelper.openAccessibilitySettings(ctx));
        addPermRow(permListBox, "Доступ к уведомлениям (SmartIsland)", st.notificationListener, () -> PermissionHelper.openNotificationListenerSettings(ctx));
        addPermRow(permListBox, "Статистика использования", st.usageStats, () -> PermissionHelper.openUsageAccessSettings(ctx));
        addPermRow(permListBox, "Без ограничений батареи", st.batteryWhitelist, () -> PermissionHelper.openBatterySettings(ctx));
        addPermRow(permListBox, "Не беспокоить (DND)", st.dndAccess, () -> PermissionHelper.openDndSettings(ctx));

        if (launcherStatusView != null) {
            boolean enabled = MinimalLauncherActivity.isLauncherEnabled(ctx);
            int pins = prefs.getLauncherPinnedPackages().size();
            launcherStatusView.setText((enabled ? "Компонент HOME включён" : "Выключен по умолчанию") + " · Закреплено: " + pins + "/8");
        }
        if (islandDiagBanner != null) {
            RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
            SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
            String diag = ctrl != null
                    ? ("Статус острова: " + ctrl.getLiveDiagnosticStatus())
                    : "Статус острова: служба спецвозможностей не подключена";
            islandDiagBanner.setText(diag);
        }
        if (blockedAppsBtn != null) {
            int cnt = prefs.getIslandBlockedNotifPackages().size();
            blockedAppsBtn.setText("Фильтр приложений уведомлений (скрыто: " + cnt + ")");
        }
    }

    private void buildContent() {
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        content.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 24));

        // 1. Themes & UI Surface Style
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Темы и стиль интерфейса"));
        LinearLayout themeBox = UiComponents.makeSurfaceSection(ctx, p);

        String activeThemeId = prefs.getThemeId();
        List<ThemeCatalog.ThemeSpec> themes = ThemeCatalog.allThemes();
        for (int i = 0; i < themes.size(); i++) {
            ThemeCatalog.ThemeSpec spec = themes.get(i);
            boolean active = spec.id.equals(activeThemeId);
            themeBox.addView(buildThemeRow(spec, active));
            if (i < themes.size() - 1) {
                View spacer = new View(ctx);
                themeBox.addView(spacer, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 6)));
            }
        }

        themeBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        TextView styleLbl = new TextView(ctx);
        styleLbl.setText("Геометрия и стиль поверхностей");
        styleLbl.setTextColor(p.textSecondary);
        styleLbl.setTextSize(12f);
        styleLbl.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        themeBox.addView(styleLbl);

        ThemeCatalog.SurfaceStyle curStyle = ThemeCatalog.SurfaceStyle.fromId(prefs.getSurfaceStyle());
        ThemeCatalog.SurfaceStyle[] allStyles = ThemeCatalog.SurfaceStyle.values();
        String[] styleNames = new String[allStyles.length];
        for (int i = 0; i < allStyles.length; i++) {
            styleNames[i] = allStyles[i].displayName;
        }
        UiComponents.SegmentedBar surfaceBar = new UiComponents.SegmentedBar(
                ctx, p, styleNames, curStyle.ordinal(), idx -> {
            String target = allStyles[idx].name();
            if (!target.equals(prefs.getSurfaceStyle())) {
                prefs.setSurfaceStyle(target);
                reloadIsland();
                CoreForegroundService.syncService(ctx);
                if (themeCallback != null) themeCallback.onThemeChanged();
            }
        });
        themeBox.addView(surfaceBar.root);
        content.addView(themeBox);

        // 2. SmartIsland / HyperIsland v2.1 section
        content.addView(UiComponents.makeSectionTitle(ctx, p, "SmartIsland 2.1 и HyperIsland"));
        LinearLayout islandBox = UiComponents.makeSurfaceSection(ctx, p);

        islandDiagBanner = UiComponents.makeNoticeBanner(ctx, p, "Статус острова: ожидание...", false);
        islandBox.addView(islandDiagBanner);

        UiComponents.SwitchRow islandSw = UiComponents.makeSwitchRow(
                ctx, p, "Включить SmartIsland", "Оборачивает вырез камеры (TYPE_ACCESSIBILITY_OVERLAY)", prefs.isIslandEnabled());
        islandSw.toggle.setOnCheckedChangeListener((b, checked) -> {
            if (bindingIslandSwitch) return;
            if (checked && !PermissionHelper.isAccessibilityEnabled(ctx)) {
                bindingIslandSwitch = true;
                b.setChecked(false);
                bindingIslandSwitch = false;
                Toast.makeText(ctx, "Сначала включите «Спецвозможности» ниже (или нажмите «Выдать через Root»)", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.setIslandEnabled(checked);
            reloadIsland();
            rootScroll.postDelayed(this::refreshPermissions, 250L);
        });
        islandBox.addView(islandSw.root);

        TextView testBtn = UiComponents.makeButton(ctx, p, "Тест острова (проверить вырез)", true, v -> {
            RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
            SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
            if (ctrl == null || !prefs.isIslandEnabled()) {
                Toast.makeText(ctx, "Сначала включите SmartIsland и спецвозможности", Toast.LENGTH_SHORT).show();
                return;
            }
            ctrl.postTestBanner();
            rootScroll.postDelayed(this::refreshPermissions, 200L);
        });
        LinearLayout.LayoutParams testLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        testLp.topMargin = ThemeTokens.dp(ctx, 6);
        islandBox.addView(testBtn, testLp);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        TextView hyperTitle = new TextView(ctx);
        hyperTitle.setText("Режим с островом Xiaomi HyperOS (DynamicIslandWindow)");
        hyperTitle.setTextColor(p.textSecondary);
        hyperTitle.setTextSize(12f);
        hyperTitle.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        islandBox.addView(hyperTitle);

        int hyperIdx = AppPrefs.HYPER_MODE_SUPPRESS_HYPER.equals(prefs.getIslandHyperMode()) ? 1
                : (AppPrefs.HYPER_MODE_ALWAYS_ON.equals(prefs.getIslandHyperMode()) ? 2 : 0);
        UiComponents.SegmentedBar hyperBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Уступать", "Подавить", "Всегда"}, hyperIdx, idx -> {
            String mode = idx == 1 ? AppPrefs.HYPER_MODE_SUPPRESS_HYPER
                    : (idx == 2 ? AppPrefs.HYPER_MODE_ALWAYS_ON : AppPrefs.HYPER_MODE_AUTO_YIELD);
            prefs.setIslandHyperMode(mode);
            reloadIsland();
            if (idx == 1) {
                Toast.makeText(ctx, "Подавление системного флага через Root. Если прошивка игнорирует — выберите «Уступать».", Toast.LENGTH_LONG).show();
            }
        });
        islandBox.addView(hyperBar.root);

        TextView visTitle = new TextView(ctx);
        visTitle.setText("Стиль пилюли SmartIsland");
        visTitle.setTextColor(p.textSecondary);
        visTitle.setTextSize(12f);
        visTitle.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 6));
        islandBox.addView(visTitle);

        String curVis = prefs.getIslandVisualStyle();
        int visIdx = AppPrefs.ISLAND_STYLE_ACCENT_RING.equals(curVis) ? 1
                : (AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(curVis) ? 2 : 0);
        UiComponents.SegmentedBar visBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Матовый", "Акцент", "Чистый OLED"}, visIdx, idx -> {
            String style = idx == 1 ? AppPrefs.ISLAND_STYLE_ACCENT_RING
                    : (idx == 2 ? AppPrefs.ISLAND_STYLE_MINIMAL_EDGE : AppPrefs.ISLAND_STYLE_CLASSIC_MATTE);
            prefs.setIslandVisualStyle(style);
            reloadIsland();
        });
        islandBox.addView(visBar.root);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addIslandToggle(islandBox, "Сплит вокруг камеры (левое + правое крыло)", prefs.isIslandSplitCutout(), prefs::setIslandSplitCutout);
        addIslandToggle(islandBox, "Медиа-плеер, обложка и эквалайзер", prefs.isIslandMediaEnabled(), prefs::setIslandMediaEnabled);
        addIslandToggle(islandBox, "Уведомления (с дедупликацией HyperOS)", prefs.isIslandNotifEnabled(), prefs::setIslandNotifEnabled);
        addIslandToggle(islandBox, "Таймер и секундомер", prefs.isIslandTimerEnabled(), prefs::setIslandTimerEnabled);
        addIslandToggle(islandBox, "Зарядка (Вт) и Bluetooth", prefs.isIslandChargingEnabled(), prefs::setIslandChargingEnabled);
        addIslandToggle(islandBox, "Скрывать на экране блокировки", prefs.isIslandHideLockscreen(), prefs::setIslandHideLockscreen);
        addIslandToggle(islandBox, "Скрывать в ландшафте / играх", prefs.isIslandHideLandscape(), prefs::setIslandHideLandscape);
        addIslandToggle(islandBox, "Показывать пилюлю в простое", prefs.isIslandShowIdle(), prefs::setIslandShowIdle);

        blockedAppsBtn = UiComponents.makeButton(ctx, p, "Фильтр приложений уведомлений", false, v -> openBlockedNotifDialog());
        LinearLayout.LayoutParams blkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blkLp.topMargin = ThemeTokens.dp(ctx, 8);
        islandBox.addView(blockedAppsBtn, blkLp);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        TextView timerLbl = new TextView(ctx);
        timerLbl.setText("Быстрый таймер / секундомер на острове");
        timerLbl.setTextColor(p.textSecondary);
        timerLbl.setTextSize(12f);
        timerLbl.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        islandBox.addView(timerLbl);

        LinearLayout timerRow = new LinearLayout(ctx);
        timerRow.setOrientation(LinearLayout.HORIZONTAL);
        int gap = ThemeTokens.dp(ctx, 6);
        addWeightBtn(timerRow, "1м", gap, () -> triggerIslandTimer(60));
        addWeightBtn(timerRow, "5м", gap, () -> triggerIslandTimer(300));
        addWeightBtn(timerRow, "Секундом.", gap, this::triggerIslandStopwatch);
        addWeightBtn(timerRow, "Стоп", 0, () -> triggerIslandTimer(0));
        islandBox.addView(timerRow);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        addSliderRow(islandBox, "Смещение X (px)", -60, 60, prefs.getIslandOffsetX(), v -> {
            prefs.setIslandOffsetX(v);
            reloadIsland();
        });
        addSliderRow(islandBox, "Смещение Y (px)", -40, 80, prefs.getIslandOffsetY(), v -> {
            prefs.setIslandOffsetY(v);
            reloadIsland();
        });
        addSliderRow(islandBox, "Ширина пилюли (dp)", 100, 280, prefs.getIslandWidthDp(), v -> {
            prefs.setIslandWidthDp(v);
            reloadIsland();
        });
        addSliderRow(islandBox, "Высота пилюли (dp)", 24, 56, prefs.getIslandHeightDp(), v -> {
            prefs.setIslandHeightDp(v);
            reloadIsland();
        });
        addSliderRow(islandBox, "Скругление (dp)", 8, 28, prefs.getIslandCornerRadiusDp(), v -> {
            prefs.setIslandCornerRadiusDp(v);
            reloadIsland();
        });
        content.addView(islandBox);

        // 3. HUD Overlay section
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Оверлей FPS и температуры (HUD)"));
        LinearLayout hudBox = UiComponents.makeSurfaceSection(ctx, p);

        int styleIdx = AppPrefs.HUD_STYLE_TWO_LINE.equals(prefs.getHudStyle()) ? 1
                : (AppPrefs.HUD_STYLE_GRAPH.equals(prefs.getHudStyle()) ? 2 : 0);
        UiComponents.SegmentedBar hudStyleBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Компакт", "Две строки", "График"}, styleIdx, idx -> {
            prefs.setHudStyle(idx == 1 ? AppPrefs.HUD_STYLE_TWO_LINE : (idx == 2 ? AppPrefs.HUD_STYLE_GRAPH : AppPrefs.HUD_STYLE_COMPACT));
            CoreForegroundService.syncService(ctx);
        });
        hudBox.addView(hudStyleBar.root);

        TextView hudTextLbl = new TextView(ctx);
        hudTextLbl.setText("Размер шрифта HUD");
        hudTextLbl.setTextColor(p.textSecondary);
        hudTextLbl.setTextSize(12f);
        hudTextLbl.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 4));
        hudBox.addView(hudTextLbl);

        UiComponents.SegmentedBar hudSizeBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"S", "M", "L"}, prefs.getHudTextSizeIdx(), idx -> {
            prefs.setHudTextSizeIdx(idx);
            CoreForegroundService.syncService(ctx);
        });
        hudBox.addView(hudSizeBar.root);

        TextView hudIntLbl = new TextView(ctx);
        hudIntLbl.setText("Интервал опроса HUD");
        hudIntLbl.setTextColor(p.textSecondary);
        hudIntLbl.setTextSize(12f);
        hudIntLbl.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 4));
        hudBox.addView(hudIntLbl);

        int curMs = prefs.getHudIntervalMs();
        int intIdx = curMs <= 650 ? 0 : (curMs >= 1600 ? 2 : 1);
        int[] intervals = {500, 1000, 2000};
        UiComponents.SegmentedBar hudIntBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"500 мс", "1000 мс", "2000 мс"}, intIdx, idx -> {
            prefs.setHudIntervalMs(intervals[idx]);
            CoreForegroundService.syncService(ctx);
        });
        hudBox.addView(hudIntBar.root);

        hudBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addHudToggle(hudBox, "FPS (ядерный FPSGO)", prefs.isHudMetricFps(), prefs::setHudMetricFps);
        addHudToggle(hudBox, "Температура батареи (°C)", prefs.isHudMetricBatteryTemp(), prefs::setHudMetricBatteryTemp);
        addHudToggle(hudBox, "Температура CPU / SoC (°C)", prefs.isHudMetricCpuTemp(), prefs::setHudMetricCpuTemp);
        addHudToggle(hudBox, "Мощность (Вт)", prefs.isHudMetricPowerMw(), prefs::setHudMetricPowerMw);
        addHudToggle(hudBox, "Ток батареи (mA)", prefs.isHudMetricChargeMa(), prefs::setHudMetricChargeMa);
        addHudToggle(hudBox, "Частота CPU (MHz)", prefs.isHudMetricCpuFreq(), prefs::setHudMetricCpuFreq);
        addHudToggle(hudBox, "Загрузка CPU (%)", prefs.isHudMetricCpuLoad(), prefs::setHudMetricCpuLoad);
        addHudToggle(hudBox, "Частота GPU (MHz)", prefs.isHudMetricGpuFreq(), prefs::setHudMetricGpuFreq);
        addHudToggle(hudBox, "Загрузка GPU (%)", prefs.isHudMetricGpuLoad(), prefs::setHudMetricGpuLoad);
        addHudToggle(hudBox, "Частота экрана (Hz)", prefs.isHudMetricRefreshHz(), prefs::setHudMetricRefreshHz);
        addHudToggle(hudBox, "Свободная ОЗУ (ГБ)", prefs.isHudMetricRam(), prefs::setHudMetricRam);
        addHudToggle(hudBox, "Сквозные касания (не мешает в играх)", prefs.isHudPassthrough(), prefs::setHudPassthrough);

        addSliderRow(hudBox, "Непрозрачность (%)", 40, 100, prefs.getHudAlphaPct(), v -> {
            prefs.setHudAlphaPct(v);
            CoreForegroundService.syncService(ctx);
        });

        TextView resetPos = UiComponents.makeButton(ctx, p, "Сбросить позицию HUD", false, v -> {
            prefs.setHudPortraitX(16);
            prefs.setHudPortraitY(96);
            prefs.setHudLandscapeX(24);
            prefs.setHudLandscapeY(48);
            CoreForegroundService.syncService(ctx);
            Toast.makeText(ctx, "Позиция HUD сброшена", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = ThemeTokens.dp(ctx, 8);
        hudBox.addView(resetPos, rlp);
        content.addView(hudBox);

        // 4. Minimal Launcher section
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Minimal Launcher"));
        LinearLayout lnBox = UiComponents.makeSurfaceSection(ctx, p);
        boolean launcherOn = MinimalLauncherActivity.isLauncherEnabled(ctx);
        UiComponents.SwitchRow lnSw = UiComponents.makeSwitchRow(
                ctx, p, "Активировать компонент HOME", "Отключён по умолчанию, пока не включите здесь", launcherOn);
        launcherStatusView = lnSw.subtitleView;
        lnSw.toggle.setOnCheckedChangeListener((b, checked) -> {
            MinimalLauncherActivity.setLauncherEnabled(ctx, checked);
            refreshPermissions();
        });
        lnBox.addView(lnSw.root);

        UiComponents.SwitchRow wpSw = UiComponents.makeSwitchRow(
                ctx, p, "Системные обои с затемнением", "", prefs.isLauncherUseWallpaper());
        wpSw.toggle.setOnCheckedChangeListener((b, checked) -> prefs.setLauncherUseWallpaper(checked));
        lnBox.addView(wpSw.root);

        UiComponents.SwitchRow telSw = UiComponents.makeSwitchRow(
                ctx, p, "Строка телеметрии под часами", "", prefs.isLauncherShowTelemetry());
        telSw.toggle.setOnCheckedChangeListener((b, checked) -> prefs.setLauncherShowTelemetry(checked));
        lnBox.addView(telSw.root);

        TextView clkLbl = new TextView(ctx);
        clkLbl.setText("Размер часов");
        clkLbl.setTextColor(p.textSecondary);
        clkLbl.setTextSize(12f);
        clkLbl.setPadding(0, ThemeTokens.dp(ctx, 8), 0, ThemeTokens.dp(ctx, 4));
        lnBox.addView(clkLbl);

        UiComponents.SegmentedBar clkBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Компакт (S)", "Стандарт (M)", "Крупно (L)"},
                prefs.getLauncherClockSizeIdx(),
                prefs::setLauncherClockSizeIdx
        );
        lnBox.addView(clkBar.root);

        addSliderRow(lnBox, "Затемнение обоев (%)", 0, 95, prefs.getLauncherDimPct(), prefs::setLauncherDimPct);

        TextView pickHome = UiComponents.makeButton(ctx, p, "Выбрать лаунчером по умолчанию", false, v -> {
            if (!MinimalLauncherActivity.isLauncherEnabled(ctx)) {
                MinimalLauncherActivity.setLauncherEnabled(ctx, true);
                lnSw.toggle.setChecked(true);
            }
            PermissionHelper.openHomeLauncherSettings(ctx);
        });
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phLp.topMargin = ThemeTokens.dp(ctx, 8);
        lnBox.addView(pickHome, phLp);
        content.addView(lnBox);

        // 5. Permissions & About
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Разрешения и о приложении"));
        LinearLayout sysBox = UiComponents.makeSurfaceSection(ctx, p);

        permListBox = new LinearLayout(ctx);
        permListBox.setOrientation(LinearLayout.VERTICAL);
        sysBox.addView(permListBox);

        TextView grantRootBtn = UiComponents.makeButton(ctx, p, "Выдать все разрешения через Root", true, v -> {
            executor.execute(() -> {
                boolean ok = PermissionHelper.grantAllViaRoot(ctx, RootShell.getInstance());
                rootScroll.post(() -> {
                    Toast.makeText(ctx, ok ? "Разрешения выданы через Root" : "Требуется активный Root", Toast.LENGTH_SHORT).show();
                    refreshPermissions();
                });
            });
        });
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = ThemeTokens.dp(ctx, 10);
        sysBox.addView(grantRootBtn, gLp);

        TextView about = new TextView(ctx);
        about.setText("RigCore 2.1.0 · io.github.adekbat307.rigcore · GPL-3.0 · Без рекламы и SDK");
        about.setTextColor(p.textMuted);
        about.setTextSize(11f);
        about.setTypeface(Typeface.MONOSPACE);
        about.setPadding(0, ThemeTokens.dp(ctx, 12), 0, 0);
        sysBox.addView(about);

        content.addView(sysBox);
        rootScroll.addView(content);
        refreshPermissions();
    }

    private View buildThemeRow(ThemeCatalog.ThemeSpec spec, boolean active) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 50));
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 8);
        row.setPadding(hp, vp, hp, vp);
        row.setBackground(UiComponents.makeBorderedDrawable(
                ctx,
                active ? p.accentMuted : p.surfaceElevated,
                active ? p.accent : p.border,
                p.style.controlRadiusDp
        ));

        // 3 color swatches (bg, surface, accent)
        LinearLayout swatches = new LinearLayout(ctx);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        addSwatch(swatches, spec.bg, spec.border);
        addSwatch(swatches, spec.surface, spec.border);
        addSwatch(swatches, spec.accent, spec.border);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        swLp.rightMargin = ThemeTokens.dp(ctx, 10);
        row.addView(swatches, swLp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText(spec.displayName);
        title.setTextColor(p.textPrimary);
        title.setTextSize(13f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(spec.subtitle);
        sub.setTextColor(p.textSecondary);
        sub.setTextSize(11f);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(ctx);
        badge.setText(active ? "АКТИВНА" : (spec.isDark ? "ТЁМН" : "СВЕТ"));
        badge.setTextColor(active ? p.accent : p.textMuted);
        badge.setTextSize(10f);
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(badge);

        row.setOnClickListener(v -> {
            if (!spec.id.equals(prefs.getThemeId())) {
                prefs.setThemeId(spec.id);
                reloadIsland();
                CoreForegroundService.syncService(ctx);
                if (themeCallback != null) themeCallback.onThemeChanged();
            }
        });
        return row;
    }

    private void addSwatch(LinearLayout container, int fillColor, int borderColor) {
        View dot = new View(ctx);
        int sz = ThemeTokens.dp(ctx, 14);
        dot.setBackground(UiComponents.makeBorderedDrawable(ctx, fillColor, borderColor, 4f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.rightMargin = ThemeTokens.dp(ctx, 3);
        container.addView(dot, lp);
    }

    private void openBlockedNotifDialog() {
        executor.execute(() -> {
            PackageManager pm = ctx.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
            List<LauncherFilter.AppEntry> entries = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(ctx.getPackageName()) || !seen.add(pkg)) continue;
                String lbl = ri.loadLabel(pm) != null ? ri.loadLabel(pm).toString() : pkg;
                entries.add(new LauncherFilter.AppEntry(pkg, lbl));
            }
            List<LauncherFilter.AppEntry> sorted = LauncherFilter.filterAndSort(entries, "");
            Set<String> blocked = prefs.getIslandBlockedNotifPackages();

            String[] labels = new String[sorted.size()];
            boolean[] checked = new boolean[sorted.size()];
            for (int i = 0; i < sorted.size(); i++) {
                LauncherFilter.AppEntry e = sorted.get(i);
                labels[i] = e.label + " (" + e.packageName + ")";
                checked[i] = blocked.contains(e.packageName);
            }

            rootScroll.post(() -> {
                new AlertDialog.Builder(ctx)
                        .setTitle("Скрыть уведомления на SmartIsland")
                        .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                        .setPositiveButton("Сохранить", (d, w) -> {
                            Set<String> next = new HashSet<>();
                            for (int i = 0; i < sorted.size(); i++) {
                                if (checked[i]) next.add(sorted.get(i).packageName);
                            }
                            prefs.setIslandBlockedNotifPackages(next);
                            refreshPermissions();
                            Toast.makeText(ctx, "Фильтр сохранён: скрыто " + next.size(), Toast.LENGTH_SHORT).show();
                        })
                        .setNeutralButton("Сбросить", (d, w) -> {
                            prefs.setIslandBlockedNotifPackages(new HashSet<>());
                            refreshPermissions();
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
            });
        });
    }

    private interface BoolConsumer {
        void accept(boolean value);
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private void addIslandToggle(LinearLayout parent, String title, boolean init, BoolConsumer consumer) {
        UiComponents.SwitchRow row = UiComponents.makeSwitchRow(ctx, p, title, "", init);
        row.toggle.setOnCheckedChangeListener((b, c) -> {
            consumer.accept(c);
            reloadIsland();
        });
        parent.addView(row.root);
    }

    private void addHudToggle(LinearLayout parent, String title, boolean init, BoolConsumer consumer) {
        UiComponents.SwitchRow row = UiComponents.makeSwitchRow(ctx, p, title, "", init);
        row.toggle.setOnCheckedChangeListener((b, c) -> {
            consumer.accept(c);
            CoreForegroundService.syncService(ctx);
        });
        parent.addView(row.root);
    }

    private void addSliderRow(LinearLayout parent, String title, int min, int max, int current, IntConsumer onCommit) {
        TextView lbl = new TextView(ctx);
        lbl.setText(title + ": " + current);
        lbl.setTextColor(p.textSecondary);
        lbl.setTextSize(12f);
        lbl.setTypeface(Typeface.MONOSPACE);
        lbl.setPadding(0, ThemeTokens.dp(ctx, 8), 0, ThemeTokens.dp(ctx, 2));
        parent.addView(lbl);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, current - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                lbl.setText(title + ": " + (min + progress));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                onCommit.accept(min + seekBar.getProgress());
            }
        });
        parent.addView(sb);
    }

    private void addPermRow(LinearLayout parent, String label, boolean granted, Runnable openAction) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 44));
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(p.textPrimary);
        tv.setTextSize(13f);
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView status = new TextView(ctx);
        status.setText(granted ? "OK" : "НЕТ");
        status.setTextColor(granted ? p.ok : p.warn);
        status.setTextSize(12f);
        status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(status);

        if (openAction != null) {
            row.setOnClickListener(v -> openAction.run());
        }
        parent.addView(row);
    }

    private void addWeightBtn(LinearLayout row, String label, int rightMargin, Runnable action) {
        TextView btn = UiComponents.makeButton(ctx, p, label, false, v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = rightMargin;
        row.addView(btn, lp);
    }

    private void reloadIsland() {
        RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
        if (acc != null) {
            acc.reloadIslandSettings();
        }
    }

    private void triggerIslandTimer(int seconds) {
        RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
        SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
        if (ctrl == null) {
            Toast.makeText(ctx, "Сначала включите SmartIsland", Toast.LENGTH_SHORT).show();
            return;
        }
        ctrl.startTimer(seconds);
    }

    private void triggerIslandStopwatch() {
        RigCoreAccessibilityService acc = RigCoreAccessibilityService.getInstance();
        SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
        if (ctrl == null) {
            Toast.makeText(ctx, "Сначала включите SmartIsland", Toast.LENGTH_SHORT).show();
            return;
        }
        ctrl.toggleStopwatch();
    }
}
