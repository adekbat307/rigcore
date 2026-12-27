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
import io.github.adekbat307.rigcore.core.PresetCatalog;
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
    private LinearLayout islandPreviewPill;
    private TextView islandPreviewLeft;
    private TextView islandPreviewRight;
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
        updateIslandPreview();
    }

    private void buildContent() {
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        content.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 24));

        // 1. Ready-to-use 1-Tap Style Templates (Shell + Theme + Font + Gauge)
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Готовые шаблоны стиля (1 тап)"));
        LinearLayout kitBox = UiComponents.makeSurfaceSection(ctx, p);
        List<PresetCatalog.StyleTemplate> kits = PresetCatalog.allStyleTemplates();
        for (int i = 0; i < kits.size(); i++) {
            PresetCatalog.StyleTemplate kit = kits.get(i);
            kitBox.addView(buildStyleTemplateRow(kit));
            if (i < kits.size() - 1) {
                View sp = new View(ctx);
                kitBox.addView(sp, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 6)));
            }
        }
        content.addView(kitBox);

        // 2. OEM Interface Style + Font Pack + 10 Color Palettes
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Оболочка и встроенные шрифты (OFL)"));
        LinearLayout styleBox = UiComponents.makeSurfaceSection(ctx, p);
        ThemeCatalog.SurfaceStyle curStyle = ThemeCatalog.SurfaceStyle.fromId(prefs.getSurfaceStyle());
        ThemeCatalog.SurfaceStyle[] allStyles = ThemeCatalog.SurfaceStyle.values();
        for (int i = 0; i < allStyles.length; i++) {
            ThemeCatalog.SurfaceStyle st = allStyles[i];
            styleBox.addView(buildSurfaceStyleRow(st, st == curStyle));
            if (i < allStyles.length - 1) {
                View sp = new View(ctx);
                styleBox.addView(sp, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 6)));
            }
        }

        styleBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        addSmallLabel(styleBox, "Шрифт интерфейса (встроенные OFL с кириллицей)");
        ThemeCatalog.FontPack curFont = ThemeCatalog.FontPack.fromId(prefs.getFontPack());
        ThemeCatalog.FontPack[] allFonts = ThemeCatalog.FontPack.values();
        String[] fontLabels = {"Inter", "Rubik", "Mono", "Систем."};
        UiComponents.SegmentedBar fontBar = new UiComponents.SegmentedBar(
                ctx, p, fontLabels, curFont.ordinal(), idx -> {
            String target = allFonts[idx].name();
            if (!target.equals(prefs.getFontPack())) {
                prefs.setFontPack(target);
                if (themeCallback != null) themeCallback.onThemeChanged();
            }
        });
        styleBox.addView(fontBar.root);
        content.addView(styleBox);

        content.addView(UiComponents.makeSectionTitle(ctx, p, "Цветовые темы (10 палитр)"));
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
        content.addView(themeBox);

        // 3. SmartIsland 2.3 / HyperIsland section + 6 1-Tap Island Templates
        content.addView(UiComponents.makeSectionTitle(ctx, p, "SmartIsland 2.3 — Шаблоны и настройка"));
        LinearLayout islandBox = UiComponents.makeSurfaceSection(ctx, p);

        // Live in-app pill preview
        LinearLayout previewWrap = new LinearLayout(ctx);
        previewWrap.setOrientation(LinearLayout.VERTICAL);
        previewWrap.setGravity(Gravity.CENTER);
        previewWrap.setPadding(0, ThemeTokens.dp(ctx, 4), 0, ThemeTokens.dp(ctx, 12));

        islandPreviewPill = new LinearLayout(ctx);
        islandPreviewPill.setOrientation(LinearLayout.HORIZONTAL);
        islandPreviewPill.setGravity(Gravity.CENTER_VERTICAL);
        islandPreviewPill.setPadding(ThemeTokens.dp(ctx, 14), ThemeTokens.dp(ctx, 7), ThemeTokens.dp(ctx, 14), ThemeTokens.dp(ctx, 7));

        islandPreviewLeft = new TextView(ctx);
        islandPreviewLeft.setText("RigCore");
        islandPreviewLeft.setTextColor(0xFFECEFF2);
        islandPreviewLeft.setTypeface(Typeface.DEFAULT_BOLD);
        islandPreviewPill.addView(islandPreviewLeft);

        View cameraDot = new View(ctx);
        cameraDot.setBackground(UiComponents.makeStyledDrawable(ctx, 0xFF000000, 0xFF2B313B, 1, 9f));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(ThemeTokens.dp(ctx, 14), ThemeTokens.dp(ctx, 14));
        dotLp.leftMargin = ThemeTokens.dp(ctx, 16);
        dotLp.rightMargin = ThemeTokens.dp(ctx, 16);
        islandPreviewPill.addView(cameraDot, dotLp);

        islandPreviewRight = new TextView(ctx);
        islandPreviewRight.setText("120 FPS");
        islandPreviewRight.setTextColor(p.accent);
        islandPreviewRight.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        islandPreviewPill.addView(islandPreviewRight);

        previewWrap.addView(islandPreviewPill, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        islandBox.addView(previewWrap);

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

        TextView testBtn = UiComponents.makeButton(ctx, p, "Тест острова (анимация и вырез)", true, v -> {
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

        addSmallLabel(islandBox, "Готовые шаблоны SmartIsland (1 тап)");
        List<PresetCatalog.IslandTemplate> islandTemplates = PresetCatalog.allIslandTemplates();
        String activeIslId = prefs.getActiveIslandTemplateId();
        for (int i = 0; i < islandTemplates.size(); i++) {
            PresetCatalog.IslandTemplate tpl = islandTemplates.get(i);
            islandBox.addView(buildIslandTemplateRow(tpl, tpl.id.equals(activeIslId)));
            if (i < islandTemplates.size() - 1) {
                View sp = new View(ctx);
                islandBox.addView(sp, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 5)));
            }
        }

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addSmallLabel(islandBox, "Режим с островом Xiaomi HyperOS (DynamicIslandWindow)");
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

        addSmallLabel(islandBox, "Стиль пилюли SmartIsland");
        String curVis = prefs.getIslandVisualStyle();
        int visIdx = AppPrefs.ISLAND_STYLE_ACCENT_RING.equals(curVis) ? 1
                : (AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(curVis) ? 2
                : (AppPrefs.ISLAND_STYLE_FROST_GLASS.equals(curVis) ? 3 : 0));
        UiComponents.SegmentedBar visBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Матовый", "Акцент", "OLED", "Стекло"}, visIdx, idx -> {
            String style = idx == 1 ? AppPrefs.ISLAND_STYLE_ACCENT_RING
                    : (idx == 2 ? AppPrefs.ISLAND_STYLE_MINIMAL_EDGE
                    : (idx == 3 ? AppPrefs.ISLAND_STYLE_FROST_GLASS : AppPrefs.ISLAND_STYLE_CLASSIC_MATTE));
            prefs.setIslandVisualStyle(style);
            updateIslandPreview();
            reloadIsland();
        });
        islandBox.addView(visBar.root);

        addSmallLabel(islandBox, "Физика анимации (морфинг и появление)");
        String curAnim = prefs.getIslandAnimStyle();
        int animIdx = AppPrefs.ISLAND_ANIM_SMOOTH.equals(curAnim) ? 1
                : (AppPrefs.ISLAND_ANIM_SNAPPY.equals(curAnim) ? 2 : 0);
        UiComponents.SegmentedBar animBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Пружина", "Плавная", "Быстрая"}, animIdx, idx -> {
            String a = idx == 1 ? AppPrefs.ISLAND_ANIM_SMOOTH
                    : (idx == 2 ? AppPrefs.ISLAND_ANIM_SNAPPY : AppPrefs.ISLAND_ANIM_SPRING);
            prefs.setIslandAnimStyle(a);
            reloadIsland();
        });
        islandBox.addView(animBar.root);

        addSmallLabel(islandBox, "Размер текста на острове");
        UiComponents.SegmentedBar textSizeBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"S", "M", "L"}, prefs.getIslandTextSizeIdx(), idx -> {
            prefs.setIslandTextSizeIdx(idx);
            updateIslandPreview();
            reloadIsland();
        });
        islandBox.addView(textSizeBar.root);

        addSmallLabel(islandBox, "Толщина обводки пилюли");
        UiComponents.SegmentedBar strokeBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Нет", "1 dp", "2 dp"}, prefs.getIslandBorderStrokeDp(), idx -> {
            prefs.setIslandBorderStrokeDp(idx);
            updateIslandPreview();
            reloadIsland();
        });
        islandBox.addView(strokeBar.root);

        addSmallLabel(islandBox, "Автоскрытие уведомлений");
        int[] hideVals = {3, 5, 8, 12};
        int curHide = prefs.getIslandNotifAutoHideSec();
        int hideIdx = 1;
        for (int i = 0; i < hideVals.length; i++) if (hideVals[i] == curHide) hideIdx = i;
        UiComponents.SegmentedBar hideBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"3 с", "5 с", "8 с", "12 с"}, hideIdx, idx -> prefs.setIslandNotifAutoHideSec(hideVals[idx]));
        islandBox.addView(hideBar.root);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addIslandToggle(islandBox, "Сплит вокруг камеры (левое + правое крыло)", prefs.isIslandSplitCutout(), prefs::setIslandSplitCutout);
        addIslandToggle(islandBox, "Медиа-плеер, обложка и 5-полосный эквалайзер", prefs.isIslandMediaEnabled(), prefs::setIslandMediaEnabled);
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
        addSmallLabel(islandBox, "Быстрый таймер / секундомер на острове");

        LinearLayout timerRow = new LinearLayout(ctx);
        timerRow.setOrientation(LinearLayout.HORIZONTAL);
        int gap = ThemeTokens.dp(ctx, 6);
        addWeightBtn(timerRow, "1м", gap, () -> triggerIslandTimer(60));
        addWeightBtn(timerRow, "5м", gap, () -> triggerIslandTimer(300));
        addWeightBtn(timerRow, "Секундом.", gap, this::triggerIslandStopwatch);
        addWeightBtn(timerRow, "Стоп", 0, () -> triggerIslandTimer(0));
        islandBox.addView(timerRow);

        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        addSliderRow(islandBox, "Непрозрачность фона (%)", 75, 100, prefs.getIslandBgAlphaPct(), v -> {
            prefs.setIslandBgAlphaPct(v);
            updateIslandPreview();
            reloadIsland();
        });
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
            updateIslandPreview();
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

        addSmallLabel(hudBox, "Размер шрифта HUD");
        UiComponents.SegmentedBar hudSizeBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"S", "M", "L"}, prefs.getHudTextSizeIdx(), idx -> {
            prefs.setHudTextSizeIdx(idx);
            CoreForegroundService.syncService(ctx);
        });
        hudBox.addView(hudSizeBar.root);

        addSmallLabel(hudBox, "Интервал опроса HUD");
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

        addSmallLabel(lnBox, "Размер часов");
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
        about.setText("RigCore 2.4.0 · io.github.adekbat307.rigcore · GPL-3.0 · Без рекламы и SDK");
        about.setTextColor(p.textMuted);
        about.setTextSize(11f);
        about.setTypeface(ThemeTokens.monoFont(ctx, false));
        about.setPadding(0, ThemeTokens.dp(ctx, 12), 0, 0);
        sysBox.addView(about);

        content.addView(sysBox);
        rootScroll.addView(content);
        refreshPermissions();
    }

    private void updateIslandPreview() {
        if (islandPreviewPill == null) return;
        String vis = prefs.getIslandVisualStyle();
        if (AppPrefs.ISLAND_STYLE_FROST_GLASS.equals(vis)) {
            int topA = Math.round(Math.min(100, prefs.getIslandBgAlphaPct()) * 205f / 100f);
            int botA = Math.round(Math.min(100, prefs.getIslandBgAlphaPct()) * 230f / 100f);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{(topA << 24) | 0x1A222E, (botA << 24) | 0x0B0E14}
            );
            gd.setStroke(Math.max(1, ThemeTokens.dp(ctx, Math.max(1, prefs.getIslandBorderStrokeDp()))), 0x55FFFFFF);
            gd.setCornerRadius(ThemeTokens.dpF(ctx, prefs.getIslandCornerRadiusDp()));
            islandPreviewPill.setBackground(gd);
        } else {
            int alpha = Math.round(prefs.getIslandBgAlphaPct() * 255f / 100f);
            int baseRgb = AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(vis) ? 0x000000 : 0x0A0B0D;
            int fill = (alpha << 24) | baseRgb;
            int strokeDp = AppPrefs.ISLAND_STYLE_MINIMAL_EDGE.equals(vis) ? 0 : prefs.getIslandBorderStrokeDp();
            int borderColor = AppPrefs.ISLAND_STYLE_ACCENT_RING.equals(vis) ? p.accent : 0xFF262B33;
            islandPreviewPill.setBackground(UiComponents.makeStyledDrawable(
                    ctx, fill, borderColor, strokeDp, prefs.getIslandCornerRadiusDp()));
        }

        int idx = prefs.getIslandTextSizeIdx();
        float mainSp = idx == 0 ? 11f : (idx == 2 ? 14f : 12.5f);
        float badgeSp = idx == 0 ? 10f : (idx == 2 ? 12.5f : 11f);
        islandPreviewLeft.setTextSize(mainSp);
        islandPreviewRight.setTextSize(badgeSp);
    }

    private View buildStyleTemplateRow(PresetCatalog.StyleTemplate kit) {
        ThemeCatalog.ThemeSpec spec = ThemeCatalog.byId(kit.themeId);
        boolean active = spec.id.equals(prefs.getThemeId())
                && kit.surfaceStyle.name().equals(prefs.getSurfaceStyle())
                && kit.fontPack.name().equals(prefs.getFontPack());

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 52));
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 8);
        row.setPadding(hp, vp, hp, vp);
        row.setBackground(UiComponents.makeStyledDrawable(
                ctx,
                active ? p.accentMuted : p.surfaceElevated,
                active ? p.accent : p.border,
                active ? 1 : p.style.borderWidthDp,
                p.style.controlRadiusDp
        ));

        LinearLayout swatches = new LinearLayout(ctx);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        addSwatch(swatches, spec.bg, spec.border);
        addSwatch(swatches, spec.accent, spec.border);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        swLp.rightMargin = ThemeTokens.dp(ctx, 10);
        row.addView(swatches, swLp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(ctx);
        title.setText(kit.name);
        title.setTextColor(p.textPrimary);
        title.setTextSize(13.5f);
        title.setTypeface(ThemeTokens.uiFont(ctx, p, true));
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(kit.description);
        sub.setTextColor(p.textSecondary);
        sub.setTextSize(11f);
        sub.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(ctx);
        badge.setText(active ? "АКТИВЕН" : "1 ТАП");
        badge.setTextColor(active ? p.accent : p.textMuted);
        badge.setTextSize(10f);
        badge.setTypeface(ThemeTokens.monoFont(ctx, true));
        row.addView(badge);

        row.setOnClickListener(v -> {
            prefs.applyStyleTemplate(kit);
            reloadIsland();
            CoreForegroundService.syncService(ctx);
            Toast.makeText(ctx, "Шаблон стиля: " + kit.name, Toast.LENGTH_SHORT).show();
            if (themeCallback != null) themeCallback.onThemeChanged();
        });
        return row;
    }

    private View buildIslandTemplateRow(PresetCatalog.IslandTemplate tpl, boolean active) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 48));
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 7);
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
        title.setText(tpl.name);
        title.setTextColor(p.textPrimary);
        title.setTextSize(13f);
        title.setTypeface(ThemeTokens.uiFont(ctx, p, true));
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(tpl.description);
        sub.setTextColor(p.textSecondary);
        sub.setTextSize(10.5f);
        sub.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(ctx);
        badge.setText(active ? "АКТИВЕН" : (tpl.widthDp + "dp"));
        badge.setTextColor(active ? p.accent : p.textMuted);
        badge.setTextSize(10f);
        badge.setTypeface(ThemeTokens.monoFont(ctx, true));
        row.addView(badge);

        row.setOnClickListener(v -> {
            prefs.applyIslandTemplate(tpl);
            updateIslandPreview();
            reloadIsland();
            Toast.makeText(ctx, "Шаблон SmartIsland: " + tpl.name, Toast.LENGTH_SHORT).show();
            if (themeCallback != null) themeCallback.onThemeChanged();
        });
        return row;
    }

    private View buildSurfaceStyleRow(ThemeCatalog.SurfaceStyle st, boolean active) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 50));
        int hp = ThemeTokens.dp(ctx, 12);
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
        title.setText(st.displayName);
        title.setTextColor(p.textPrimary);
        title.setTextSize(13.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(st.subtitle);
        sub.setTextColor(p.textSecondary);
        sub.setTextSize(11f);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(ctx);
        badge.setText(active ? "АКТИВЕН" : Math.round(st.cardRadiusDp) + "dp");
        badge.setTextColor(active ? p.accent : p.textMuted);
        badge.setTextSize(10f);
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(badge);

        row.setOnClickListener(v -> {
            if (!st.name().equals(prefs.getSurfaceStyle())) {
                prefs.setSurfaceStyle(st.name());
                reloadIsland();
                CoreForegroundService.syncService(ctx);
                if (themeCallback != null) themeCallback.onThemeChanged();
            }
        });
        return row;
    }

    private View buildThemeRow(ThemeCatalog.ThemeSpec spec, boolean active) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 50));
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 8);
        row.setPadding(hp, vp, hp, vp);
        row.setBackground(UiComponents.makeStyledDrawable(
                ctx,
                active ? p.accentMuted : p.surfaceElevated,
                active ? p.accent : p.border,
                active ? 1 : p.style.borderWidthDp,
                p.style.controlRadiusDp
        ));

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

    private void addSmallLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(p.textSecondary);
        tv.setTextSize(12f);
        tv.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 5));
        parent.addView(tv);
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
