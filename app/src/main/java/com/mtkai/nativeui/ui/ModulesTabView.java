package com.mtkai.nativeui.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.mtkai.nativeui.core.AppPrefs;
import com.mtkai.nativeui.core.CoreForegroundService;
import com.mtkai.nativeui.core.PermissionHelper;
import com.mtkai.nativeui.core.RootShell;
import com.mtkai.nativeui.core.ThemeTokens;
import com.mtkai.nativeui.gamespace.ExtremeAccessibilityService;
import com.mtkai.nativeui.island.SmartIslandOverlayController;
import com.mtkai.nativeui.launcher.MinimalLauncherActivity;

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
    }

    private void buildContent() {
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        content.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 24));

        // 1. SmartIsland section
        content.addView(UiComponents.makeSectionTitle(ctx, p, "SmartIsland и HyperIsland"));
        LinearLayout islandBox = UiComponents.makeSurfaceSection(ctx, p);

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
        });
        islandBox.addView(islandSw.root);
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
        islandBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addIslandToggle(islandBox, "Медиа-плеер и обложка", prefs.isIslandMediaEnabled(), v -> prefs.setIslandMediaEnabled(v));
        addIslandToggle(islandBox, "Уведомления (с дедупликацией HyperOS)", prefs.isIslandNotifEnabled(), v -> prefs.setIslandNotifEnabled(v));
        addIslandToggle(islandBox, "Зарядка (Вт) и Bluetooth", prefs.isIslandChargingEnabled(), v -> prefs.setIslandChargingEnabled(v));
        addIslandToggle(islandBox, "Скрывать на экране блокировки", prefs.isIslandHideLockscreen(), v -> prefs.setIslandHideLockscreen(v));
        addIslandToggle(islandBox, "Скрывать в ландшафте / играх", prefs.isIslandHideLandscape(), v -> prefs.setIslandHideLandscape(v));
        addIslandToggle(islandBox, "Показывать пилюлю в простое", prefs.isIslandShowIdle(), v -> prefs.setIslandShowIdle(v));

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
        addSliderRow(islandBox, "Смещение Y (px)", -40, 80, prefs.getIslandOffsetY(), v -> {
            prefs.setIslandOffsetY(v);
            reloadIsland();
        });
        addSliderRow(islandBox, "Ширина пилюли (dp)", 100, 240, prefs.getIslandWidthDp(), v -> {
            prefs.setIslandWidthDp(v);
            reloadIsland();
        });
        content.addView(islandBox);

        // 2. HUD Overlay section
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
        hudBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        addHudToggle(hudBox, "FPS (ядерный FPSGO)", prefs.isHudMetricFps(), v -> prefs.setHudMetricFps(v));
        addHudToggle(hudBox, "Температура батареи (°C)", prefs.isHudMetricBatteryTemp(), v -> prefs.setHudMetricBatteryTemp(v));
        addHudToggle(hudBox, "Температура CPU / SoC (°C)", prefs.isHudMetricCpuTemp(), v -> prefs.setHudMetricCpuTemp(v));
        addHudToggle(hudBox, "Мощность (Вт)", prefs.isHudMetricPowerMw(), v -> prefs.setHudMetricPowerMw(v));
        addHudToggle(hudBox, "Частота CPU (MHz)", prefs.isHudMetricCpuFreq(), v -> prefs.setHudMetricCpuFreq(v));
        addHudToggle(hudBox, "Частота GPU (MHz)", prefs.isHudMetricGpuFreq(), v -> prefs.setHudMetricGpuFreq(v));
        addHudToggle(hudBox, "Частота экрана (Hz)", prefs.isHudMetricRefreshHz(), v -> prefs.setHudMetricRefreshHz(v));
        addHudToggle(hudBox, "Свободная ОЗУ (ГБ)", prefs.isHudMetricRam(), v -> prefs.setHudMetricRam(v));
        addHudToggle(hudBox, "Сквозные касания (не мешает в играх)", prefs.isHudPassthrough(), v -> prefs.setHudPassthrough(v));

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

        // 3. Minimal Launcher section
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

        // 4. Permissions & Theme
        content.addView(UiComponents.makeSectionTitle(ctx, p, "Разрешения и оформление"));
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

        sysBox.addView(UiComponents.makeHairlineDivider(ctx, p));
        UiComponents.SegmentedBar themeBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Тёмная тема", "Светлая тема"}, prefs.isDarkTheme() ? 0 : 1, idx -> {
            boolean wantDark = (idx == 0);
            if (wantDark != prefs.isDarkTheme()) {
                prefs.setDarkTheme(wantDark);
                if (themeCallback != null) themeCallback.onThemeChanged();
            }
        });
        sysBox.addView(themeBar.root);

        TextView about = new TextView(ctx);
        about.setText("Extreme Manager 2.0.0 · com.mtkai.nativeui · Без рекламы и сторонних SDK");
        about.setTextColor(p.textMuted);
        about.setTextSize(11f);
        about.setTypeface(Typeface.MONOSPACE);
        about.setPadding(0, ThemeTokens.dp(ctx, 10), 0, 0);
        sysBox.addView(about);

        content.addView(sysBox);
        rootScroll.addView(content);
        refreshPermissions();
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
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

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
        ExtremeAccessibilityService acc = ExtremeAccessibilityService.getInstance();
        if (acc != null) {
            acc.reloadIslandSettings();
        }
    }

    private void triggerIslandTimer(int seconds) {
        ExtremeAccessibilityService acc = ExtremeAccessibilityService.getInstance();
        SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
        if (ctrl == null) {
            Toast.makeText(ctx, "Сначала включите SmartIsland", Toast.LENGTH_SHORT).show();
            return;
        }
        ctrl.startTimer(seconds);
    }

    private void triggerIslandStopwatch() {
        ExtremeAccessibilityService acc = ExtremeAccessibilityService.getInstance();
        SmartIslandOverlayController ctrl = acc != null ? acc.getIslandController() : null;
        if (ctrl == null) {
            Toast.makeText(ctx, "Сначала включите SmartIsland", Toast.LENGTH_SHORT).show();
            return;
        }
        ctrl.toggleStopwatch();
    }
}
