package io.github.adekbat307.rigcore.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AppPrefs {

    public static final String PREFS_NAME = "rigcore_prefs";

    public static final String HYPER_MODE_AUTO_YIELD = "AUTO_YIELD";
    public static final String HYPER_MODE_SUPPRESS_HYPER = "SUPPRESS_HYPER";
    public static final String HYPER_MODE_ALWAYS_ON = "ALWAYS_ON";

    public static final String HUD_STYLE_COMPACT = "COMPACT";
    public static final String HUD_STYLE_TWO_LINE = "TWO_LINE";
    public static final String HUD_STYLE_GRAPH = "GRAPH";

    public static final String ISLAND_STYLE_CLASSIC_MATTE = "CLASSIC_MATTE";
    public static final String ISLAND_STYLE_ACCENT_RING = "ACCENT_RING";
    public static final String ISLAND_STYLE_MINIMAL_EDGE = "MINIMAL_EDGE";

    public static final String ISLAND_ANIM_SPRING = "SPRING";
    public static final String ISLAND_ANIM_SMOOTH = "SMOOTH";
    public static final String ISLAND_ANIM_SNAPPY = "SNAPPY";

    private static final String KEY_DARK_THEME = "ui_dark_theme";
    private static final String KEY_THEME_ID = "ui_theme_id";
    private static final String KEY_SURFACE_STYLE = "ui_surface_style";
    private static final String KEY_FONT_PACK = "ui_font_pack";
    private static final String KEY_ACTIVE_PHONE_PRESET = "phone_active_preset_id";
    private static final String KEY_ACTIVE_ISLAND_TEMPLATE = "island_active_template_id";
    private static final String KEY_DASHBOARD_GAUGE_MODE = "ui_dashboard_gauge_mode";
    private static final String KEY_THERMAL_SAFETY_GUARD = "thermal_safety_guard";
    private static final String KEY_THERMAL_SAFETY_BAT_MAX_C = "thermal_safety_bat_max_c";
    private static final String KEY_MANUAL_DETAIL_MODE = "manual_detail_mode";
    private static final String KEY_ISLAND_VISUAL_STYLE = "island_visual_style";
    private static final String KEY_ISLAND_ANIM_STYLE = "island_anim_style";
    private static final String KEY_ISLAND_TEXT_SIZE_IDX = "island_text_size_idx";
    private static final String KEY_ISLAND_BG_ALPHA_PCT = "island_bg_alpha_pct";
    private static final String KEY_ISLAND_NOTIF_AUTOHIDE_SEC = "island_notif_autohide_sec";
    private static final String KEY_ISLAND_BORDER_STROKE_DP = "island_border_stroke_dp";
    private static final String KEY_ISLAND_SPLIT_CUTOUT = "island_split_cutout";
    private static final String KEY_LAUNCHER_CLOCK_SIZE = "launcher_clock_size";

    private static final String KEY_ISLAND_ENABLED = "island_enabled";
    private static final String KEY_ISLAND_HYPER_MODE = "island_hyper_mode";
    private static final String KEY_ISLAND_SHOW_IDLE = "island_show_idle";
    private static final String KEY_ISLAND_HIDE_LOCKSCREEN = "island_hide_lockscreen";
    private static final String KEY_ISLAND_HIDE_LANDSCAPE = "island_hide_landscape";
    private static final String KEY_ISLAND_OFFSET_X = "island_offset_x";
    private static final String KEY_ISLAND_OFFSET_Y = "island_offset_y";
    private static final String KEY_ISLAND_WIDTH_DP = "island_width_dp";
    private static final String KEY_ISLAND_HEIGHT_DP = "island_height_dp";
    private static final String KEY_ISLAND_CORNER_RADIUS_DP = "island_corner_radius_dp";
    private static final String KEY_ISLAND_NOTIF_ENABLED = "island_notif_enabled";
    private static final String KEY_ISLAND_MEDIA_ENABLED = "island_media_enabled";
    private static final String KEY_ISLAND_TIMER_ENABLED = "island_timer_enabled";
    private static final String KEY_ISLAND_CHARGING_ENABLED = "island_charging_enabled";
    private static final String KEY_ISLAND_BLOCKED_NOTIF_PKGS = "island_blocked_notif_pkgs";
    private static final String KEY_SAVED_SUPPORT_DYNAMIC_ISLAND = "island_saved_support_dynamic";

    private static final String KEY_HUD_ENABLED = "hud_enabled";
    private static final String KEY_HUD_STYLE = "hud_style";
    private static final String KEY_HUD_ALPHA_PCT = "hud_alpha_pct";
    private static final String KEY_HUD_TEXT_SIZE_IDX = "hud_text_size_idx";
    private static final String KEY_HUD_INTERVAL_MS = "hud_interval_ms";
    private static final String KEY_HUD_PASSTHROUGH = "hud_passthrough";
    private static final String KEY_HUD_METRIC_FPS = "hud_metric_fps";
    private static final String KEY_HUD_METRIC_BATTERY_TEMP = "hud_metric_battery_temp";
    private static final String KEY_HUD_METRIC_CPU_TEMP = "hud_metric_cpu_temp";
    private static final String KEY_HUD_METRIC_CPU_FREQ = "hud_metric_cpu_freq";
    private static final String KEY_HUD_METRIC_CPU_LOAD = "hud_metric_cpu_load";
    private static final String KEY_HUD_METRIC_GPU_FREQ = "hud_metric_gpu_freq";
    private static final String KEY_HUD_METRIC_GPU_LOAD = "hud_metric_gpu_load";
    private static final String KEY_HUD_METRIC_RAM = "hud_metric_ram";
    private static final String KEY_HUD_METRIC_POWER_MW = "hud_metric_power_mw";
    private static final String KEY_HUD_METRIC_CHARGE_MA = "hud_metric_charge_ma";
    private static final String KEY_HUD_METRIC_REFRESH_HZ = "hud_metric_refresh_hz";
    private static final String KEY_HUD_PORTRAIT_X = "hud_portrait_x";
    private static final String KEY_HUD_PORTRAIT_Y = "hud_portrait_y";
    private static final String KEY_HUD_LANDSCAPE_X = "hud_landscape_x";
    private static final String KEY_HUD_LANDSCAPE_Y = "hud_landscape_y";

    private static final String KEY_GAME_SPACE_ENABLED = "gamespace_enabled";
    private static final String KEY_GAME_DRAWER_SIDE_LEFT = "gamespace_drawer_left";

    private static final String KEY_LAUNCHER_PINNED_PKGS = "launcher_pinned_pkgs_csv";
    private static final String KEY_LAUNCHER_USE_WALLPAPER = "launcher_use_wallpaper";
    private static final String KEY_LAUNCHER_DIM_PCT = "launcher_dim_pct";
    private static final String KEY_LAUNCHER_SHOW_TELEMETRY = "launcher_show_telemetry";

    private final SharedPreferences prefs;

    public AppPrefs(Context ctx) {
        Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        this.prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return prefs;
    }

    public void registerListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    public void unregisterListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }

    // Theme & Surface Style

    public String getThemeId() {
        String id = prefs.getString(KEY_THEME_ID, null);
        if (id != null && !id.isEmpty()) {
            return ThemeCatalog.byId(id).id;
        }
        return ThemeCatalog.ID_ARCH_DARK;
    }

    public void setThemeId(String themeId) {
        ThemeCatalog.ThemeSpec spec = ThemeCatalog.byId(themeId);
        prefs.edit()
                .putString(KEY_THEME_ID, spec.id)
                .putBoolean(KEY_DARK_THEME, spec.isDark)
                .apply();
    }

    public String getSurfaceStyle() {
        return ThemeCatalog.SurfaceStyle.fromId(prefs.getString(KEY_SURFACE_STYLE, "TUI")).name();
    }

    public void setSurfaceStyle(String style) {
        prefs.edit().putString(KEY_SURFACE_STYLE, ThemeCatalog.SurfaceStyle.fromId(style).name()).apply();
    }

    public String getFontPack() {
        return ThemeCatalog.FontPack.fromId(prefs.getString(KEY_FONT_PACK, "JETBRAINS_MONO")).name();
    }

    public void setFontPack(String fontPack) {
        prefs.edit().putString(KEY_FONT_PACK, ThemeCatalog.FontPack.fromId(fontPack).name()).apply();
    }

    public String getActivePhonePresetId() {
        return prefs.getString(KEY_ACTIVE_PHONE_PRESET, "daily_balance");
    }

    public void setActivePhonePresetId(String id) {
        prefs.edit().putString(KEY_ACTIVE_PHONE_PRESET, id != null ? id : "daily_balance").apply();
    }

    public String getActiveIslandTemplateId() {
        return prefs.getString(KEY_ACTIVE_ISLAND_TEMPLATE, "hyperos_focus");
    }

    public void setActiveIslandTemplateId(String id) {
        prefs.edit().putString(KEY_ACTIVE_ISLAND_TEMPLATE, id != null ? id : "hyperos_focus").apply();
    }

    public void applyIslandTemplate(PresetCatalog.IslandTemplate tpl) {
        if (tpl == null) return;
        prefs.edit()
                .putString(KEY_ACTIVE_ISLAND_TEMPLATE, tpl.id)
                .putString(KEY_ISLAND_VISUAL_STYLE, tpl.visualStyle)
                .putString(KEY_ISLAND_ANIM_STYLE, tpl.animStyle)
                .putString(KEY_ISLAND_HYPER_MODE, tpl.hyperMode)
                .putBoolean(KEY_ISLAND_SPLIT_CUTOUT, tpl.splitCutout)
                .putInt(KEY_ISLAND_WIDTH_DP, clamp(tpl.widthDp, 88, 280))
                .putInt(KEY_ISLAND_HEIGHT_DP, clamp(tpl.heightDp, 24, 56))
                .putInt(KEY_ISLAND_CORNER_RADIUS_DP, clamp(tpl.cornerRadiusDp, 8, 28))
                .putInt(KEY_ISLAND_BG_ALPHA_PCT, clamp(tpl.bgAlphaPct, 75, 100))
                .putInt(KEY_ISLAND_BORDER_STROKE_DP, clamp(tpl.borderStrokeDp, 0, 2))
                .putInt(KEY_ISLAND_TEXT_SIZE_IDX, clamp(tpl.textSizeIdx, 0, 2))
                .putInt(KEY_ISLAND_NOTIF_AUTOHIDE_SEC, clamp(tpl.autoHideSec, 3, 12))
                .putBoolean(KEY_ISLAND_SHOW_IDLE, tpl.showIdle)
                .putBoolean(KEY_ISLAND_HIDE_LANDSCAPE, tpl.hideLandscape)
                .apply();
    }

    public boolean isDarkTheme() {
        return ThemeCatalog.byId(getThemeId()).isDark;
    }

    public void setDarkTheme(boolean dark) {
        setThemeId(dark ? ThemeCatalog.ID_ARCH_DARK : ThemeCatalog.ID_MINT_DARK);
    }

    public String getIslandVisualStyle() {
        String s = prefs.getString(KEY_ISLAND_VISUAL_STYLE, ISLAND_STYLE_CLASSIC_MATTE);
        if (ISLAND_STYLE_ACCENT_RING.equals(s) || ISLAND_STYLE_MINIMAL_EDGE.equals(s)) {
            return s;
        }
        return ISLAND_STYLE_CLASSIC_MATTE;
    }

    public void setIslandVisualStyle(String style) {
        String norm = ISLAND_STYLE_CLASSIC_MATTE;
        if (ISLAND_STYLE_ACCENT_RING.equals(style) || ISLAND_STYLE_MINIMAL_EDGE.equals(style)) {
            norm = style;
        }
        prefs.edit().putString(KEY_ISLAND_VISUAL_STYLE, norm).apply();
    }

    public boolean isIslandSplitCutout() {
        return prefs.getBoolean(KEY_ISLAND_SPLIT_CUTOUT, true);
    }

    public void setIslandSplitCutout(boolean split) {
        prefs.edit().putBoolean(KEY_ISLAND_SPLIT_CUTOUT, split).apply();
    }

    public int getLauncherClockSizeIdx() {
        return clamp(prefs.getInt(KEY_LAUNCHER_CLOCK_SIZE, 1), 0, 2);
    }

    public void setLauncherClockSizeIdx(int idx) {
        prefs.edit().putInt(KEY_LAUNCHER_CLOCK_SIZE, clamp(idx, 0, 2)).apply();
    }

    public boolean isDashboardGaugeMode() {
        return prefs.getBoolean(KEY_DASHBOARD_GAUGE_MODE, false);
    }

    public void setDashboardGaugeMode(boolean gaugeMode) {
        prefs.edit().putBoolean(KEY_DASHBOARD_GAUGE_MODE, gaugeMode).apply();
    }

    public boolean isThermalSafetyGuardEnabled() {
        return getThermalSafetyBatteryLimitC() > 0;
    }

    public void setThermalSafetyGuardEnabled(boolean enabled) {
        setThermalSafetyBatteryLimitC(enabled ? 50 : 0);
    }

    /**
     * Battery temperature limit in Celsius for software thermal auto-fallback.
     * 0 = disabled (default; kernel hardware trip ~119C always remains active).
     */
    public int getThermalSafetyBatteryLimitC() {
        if (prefs.contains(KEY_THERMAL_SAFETY_BAT_MAX_C)) {
            int val = prefs.getInt(KEY_THERMAL_SAFETY_BAT_MAX_C, 0);
            if (val == 47 || val == 50 || val == 54) {
                return val;
            }
            return 0;
        }
        return 0;
    }

    public void setThermalSafetyBatteryLimitC(int limitC) {
        int norm = (limitC == 47 || limitC == 50 || limitC == 54) ? limitC : 0;
        prefs.edit()
                .putInt(KEY_THERMAL_SAFETY_BAT_MAX_C, norm)
                .putBoolean(KEY_THERMAL_SAFETY_GUARD, norm > 0)
                .apply();
    }

    /**
     * Reference manual display detail mode: 0 = Simple, 1 = Technical, 2 = Both (default).
     */
    public int getManualDetailMode() {
        return clamp(prefs.getInt(KEY_MANUAL_DETAIL_MODE, 2), 0, 2);
    }

    public void setManualDetailMode(int mode) {
        prefs.edit().putInt(KEY_MANUAL_DETAIL_MODE, clamp(mode, 0, 2)).apply();
    }

    public String getIslandAnimStyle() {
        String s = prefs.getString(KEY_ISLAND_ANIM_STYLE, ISLAND_ANIM_SPRING);
        if (ISLAND_ANIM_SMOOTH.equals(s) || ISLAND_ANIM_SNAPPY.equals(s)) {
            return s;
        }
        return ISLAND_ANIM_SPRING;
    }

    public void setIslandAnimStyle(String style) {
        String norm = ISLAND_ANIM_SPRING;
        if (ISLAND_ANIM_SMOOTH.equals(style) || ISLAND_ANIM_SNAPPY.equals(style)) {
            norm = style;
        }
        prefs.edit().putString(KEY_ISLAND_ANIM_STYLE, norm).apply();
    }

    public int getIslandTextSizeIdx() {
        return clamp(prefs.getInt(KEY_ISLAND_TEXT_SIZE_IDX, 1), 0, 2);
    }

    public void setIslandTextSizeIdx(int idx) {
        prefs.edit().putInt(KEY_ISLAND_TEXT_SIZE_IDX, clamp(idx, 0, 2)).apply();
    }

    public int getIslandBgAlphaPct() {
        return clamp(prefs.getInt(KEY_ISLAND_BG_ALPHA_PCT, 96), 75, 100);
    }

    public void setIslandBgAlphaPct(int pct) {
        prefs.edit().putInt(KEY_ISLAND_BG_ALPHA_PCT, clamp(pct, 75, 100)).apply();
    }

    public int getIslandNotifAutoHideSec() {
        return clamp(prefs.getInt(KEY_ISLAND_NOTIF_AUTOHIDE_SEC, 5), 3, 12);
    }

    public void setIslandNotifAutoHideSec(int sec) {
        prefs.edit().putInt(KEY_ISLAND_NOTIF_AUTOHIDE_SEC, clamp(sec, 3, 12)).apply();
    }

    public int getIslandBorderStrokeDp() {
        return clamp(prefs.getInt(KEY_ISLAND_BORDER_STROKE_DP, 1), 0, 2);
    }

    public void setIslandBorderStrokeDp(int dp) {
        prefs.edit().putInt(KEY_ISLAND_BORDER_STROKE_DP, clamp(dp, 0, 2)).apply();
    }

    // SmartIsland

    public boolean isIslandEnabled() {
        return prefs.getBoolean(KEY_ISLAND_ENABLED, false);
    }

    public void setIslandEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ISLAND_ENABLED, enabled).apply();
    }

    public String getIslandHyperMode() {
        String mode = prefs.getString(KEY_ISLAND_HYPER_MODE, HYPER_MODE_AUTO_YIELD);
        if (HYPER_MODE_SUPPRESS_HYPER.equals(mode) || HYPER_MODE_ALWAYS_ON.equals(mode)) {
            return mode;
        }
        return HYPER_MODE_AUTO_YIELD;
    }

    public void setIslandHyperMode(String mode) {
        String normalized = HYPER_MODE_AUTO_YIELD;
        if (HYPER_MODE_SUPPRESS_HYPER.equals(mode) || HYPER_MODE_ALWAYS_ON.equals(mode)) {
            normalized = mode;
        }
        prefs.edit().putString(KEY_ISLAND_HYPER_MODE, normalized).apply();
    }

    public boolean isIslandShowIdle() {
        return prefs.getBoolean(KEY_ISLAND_SHOW_IDLE, false);
    }

    public void setIslandShowIdle(boolean showIdle) {
        prefs.edit().putBoolean(KEY_ISLAND_SHOW_IDLE, showIdle).apply();
    }

    public boolean isIslandHideLockscreen() {
        return prefs.getBoolean(KEY_ISLAND_HIDE_LOCKSCREEN, false);
    }

    public void setIslandHideLockscreen(boolean hide) {
        prefs.edit().putBoolean(KEY_ISLAND_HIDE_LOCKSCREEN, hide).apply();
    }

    public boolean isIslandHideLandscape() {
        return prefs.getBoolean(KEY_ISLAND_HIDE_LANDSCAPE, true);
    }

    public void setIslandHideLandscape(boolean hide) {
        prefs.edit().putBoolean(KEY_ISLAND_HIDE_LANDSCAPE, hide).apply();
    }

    public int getIslandOffsetX() {
        return prefs.getInt(KEY_ISLAND_OFFSET_X, 0);
    }

    public void setIslandOffsetX(int offsetPx) {
        prefs.edit().putInt(KEY_ISLAND_OFFSET_X, offsetPx).apply();
    }

    public int getIslandOffsetY() {
        return prefs.getInt(KEY_ISLAND_OFFSET_Y, 0);
    }

    public void setIslandOffsetY(int offsetPx) {
        prefs.edit().putInt(KEY_ISLAND_OFFSET_Y, offsetPx).apply();
    }

    public int getIslandWidthDp() {
        return prefs.getInt(KEY_ISLAND_WIDTH_DP, 136);
    }

    public void setIslandWidthDp(int widthDp) {
        prefs.edit().putInt(KEY_ISLAND_WIDTH_DP, clamp(widthDp, 88, 280)).apply();
    }

    public int getIslandHeightDp() {
        return prefs.getInt(KEY_ISLAND_HEIGHT_DP, 34);
    }

    public void setIslandHeightDp(int heightDp) {
        prefs.edit().putInt(KEY_ISLAND_HEIGHT_DP, clamp(heightDp, 24, 56)).apply();
    }

    public int getIslandCornerRadiusDp() {
        return prefs.getInt(KEY_ISLAND_CORNER_RADIUS_DP, 18);
    }

    public void setIslandCornerRadiusDp(int radiusDp) {
        prefs.edit().putInt(KEY_ISLAND_CORNER_RADIUS_DP, clamp(radiusDp, 8, 28)).apply();
    }

    public boolean isIslandNotifEnabled() {
        return prefs.getBoolean(KEY_ISLAND_NOTIF_ENABLED, true);
    }

    public void setIslandNotifEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ISLAND_NOTIF_ENABLED, enabled).apply();
    }

    public boolean isIslandMediaEnabled() {
        return prefs.getBoolean(KEY_ISLAND_MEDIA_ENABLED, true);
    }

    public void setIslandMediaEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ISLAND_MEDIA_ENABLED, enabled).apply();
    }

    public boolean isIslandTimerEnabled() {
        return prefs.getBoolean(KEY_ISLAND_TIMER_ENABLED, true);
    }

    public void setIslandTimerEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ISLAND_TIMER_ENABLED, enabled).apply();
    }

    public boolean isIslandChargingEnabled() {
        return prefs.getBoolean(KEY_ISLAND_CHARGING_ENABLED, true);
    }

    public void setIslandChargingEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ISLAND_CHARGING_ENABLED, enabled).apply();
    }

    public Set<String> getIslandBlockedNotifPackages() {
        Set<String> stored = prefs.getStringSet(KEY_ISLAND_BLOCKED_NOTIF_PKGS, null);
        if (stored == null) {
            return new HashSet<>();
        }
        return new HashSet<>(stored);
    }

    public void setIslandBlockedNotifPackages(Set<String> packages) {
        Set<String> copy = packages != null ? new HashSet<>(packages) : new HashSet<>();
        prefs.edit().putStringSet(KEY_ISLAND_BLOCKED_NOTIF_PKGS, copy).apply();
    }

    public String getSavedSupportDynamicIsland() {
        return prefs.getString(KEY_SAVED_SUPPORT_DYNAMIC_ISLAND, null);
    }

    public void setSavedSupportDynamicIsland(String value) {
        if (value == null) {
            prefs.edit().remove(KEY_SAVED_SUPPORT_DYNAMIC_ISLAND).apply();
        } else {
            prefs.edit().putString(KEY_SAVED_SUPPORT_DYNAMIC_ISLAND, value).apply();
        }
    }

    // HUD

    public boolean isHudEnabled() {
        return prefs.getBoolean(KEY_HUD_ENABLED, false);
    }

    public void setHudEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_ENABLED, enabled).apply();
    }

    public String getHudStyle() {
        String style = prefs.getString(KEY_HUD_STYLE, HUD_STYLE_COMPACT);
        if (HUD_STYLE_TWO_LINE.equals(style) || HUD_STYLE_GRAPH.equals(style)) {
            return style;
        }
        return HUD_STYLE_COMPACT;
    }

    public void setHudStyle(String style) {
        String normalized = HUD_STYLE_COMPACT;
        if (HUD_STYLE_TWO_LINE.equals(style) || HUD_STYLE_GRAPH.equals(style)) {
            normalized = style;
        }
        prefs.edit().putString(KEY_HUD_STYLE, normalized).apply();
    }

    public int getHudAlphaPct() {
        return clamp(prefs.getInt(KEY_HUD_ALPHA_PCT, 85), 40, 100);
    }

    public void setHudAlphaPct(int alphaPct) {
        prefs.edit().putInt(KEY_HUD_ALPHA_PCT, clamp(alphaPct, 40, 100)).apply();
    }

    public int getHudTextSizeIdx() {
        return clamp(prefs.getInt(KEY_HUD_TEXT_SIZE_IDX, 1), 0, 2);
    }

    public void setHudTextSizeIdx(int idx) {
        prefs.edit().putInt(KEY_HUD_TEXT_SIZE_IDX, clamp(idx, 0, 2)).apply();
    }

    public int getHudIntervalMs() {
        return clamp(prefs.getInt(KEY_HUD_INTERVAL_MS, 1000), 500, 2000);
    }

    public void setHudIntervalMs(int intervalMs) {
        prefs.edit().putInt(KEY_HUD_INTERVAL_MS, clamp(intervalMs, 500, 2000)).apply();
    }

    public boolean isHudPassthrough() {
        return prefs.getBoolean(KEY_HUD_PASSTHROUGH, false);
    }

    public void setHudPassthrough(boolean passthrough) {
        prefs.edit().putBoolean(KEY_HUD_PASSTHROUGH, passthrough).apply();
    }

    public boolean isHudMetricFps() {
        return prefs.getBoolean(KEY_HUD_METRIC_FPS, true);
    }

    public void setHudMetricFps(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_FPS, enabled).apply();
    }

    public boolean isHudMetricBatteryTemp() {
        return prefs.getBoolean(KEY_HUD_METRIC_BATTERY_TEMP, true);
    }

    public void setHudMetricBatteryTemp(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_BATTERY_TEMP, enabled).apply();
    }

    public boolean isHudMetricCpuTemp() {
        return prefs.getBoolean(KEY_HUD_METRIC_CPU_TEMP, false);
    }

    public void setHudMetricCpuTemp(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_CPU_TEMP, enabled).apply();
    }

    public boolean isHudMetricCpuFreq() {
        return prefs.getBoolean(KEY_HUD_METRIC_CPU_FREQ, false);
    }

    public void setHudMetricCpuFreq(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_CPU_FREQ, enabled).apply();
    }

    public boolean isHudMetricCpuLoad() {
        return prefs.getBoolean(KEY_HUD_METRIC_CPU_LOAD, false);
    }

    public void setHudMetricCpuLoad(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_CPU_LOAD, enabled).apply();
    }

    public boolean isHudMetricGpuFreq() {
        return prefs.getBoolean(KEY_HUD_METRIC_GPU_FREQ, false);
    }

    public void setHudMetricGpuFreq(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_GPU_FREQ, enabled).apply();
    }

    public boolean isHudMetricGpuLoad() {
        return prefs.getBoolean(KEY_HUD_METRIC_GPU_LOAD, false);
    }

    public void setHudMetricGpuLoad(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_GPU_LOAD, enabled).apply();
    }

    public boolean isHudMetricRam() {
        return prefs.getBoolean(KEY_HUD_METRIC_RAM, false);
    }

    public void setHudMetricRam(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_RAM, enabled).apply();
    }

    public boolean isHudMetricPowerMw() {
        return prefs.getBoolean(KEY_HUD_METRIC_POWER_MW, false);
    }

    public void setHudMetricPowerMw(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_POWER_MW, enabled).apply();
    }

    public boolean isHudMetricChargeMa() {
        return prefs.getBoolean(KEY_HUD_METRIC_CHARGE_MA, false);
    }

    public void setHudMetricChargeMa(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_CHARGE_MA, enabled).apply();
    }

    public boolean isHudMetricRefreshHz() {
        return prefs.getBoolean(KEY_HUD_METRIC_REFRESH_HZ, false);
    }

    public void setHudMetricRefreshHz(boolean enabled) {
        prefs.edit().putBoolean(KEY_HUD_METRIC_REFRESH_HZ, enabled).apply();
    }

    public int getHudPortraitX() {
        return prefs.getInt(KEY_HUD_PORTRAIT_X, 16);
    }

    public void setHudPortraitX(int x) {
        prefs.edit().putInt(KEY_HUD_PORTRAIT_X, x).apply();
    }

    public int getHudPortraitY() {
        return prefs.getInt(KEY_HUD_PORTRAIT_Y, 96);
    }

    public void setHudPortraitY(int y) {
        prefs.edit().putInt(KEY_HUD_PORTRAIT_Y, y).apply();
    }

    public int getHudLandscapeX() {
        return prefs.getInt(KEY_HUD_LANDSCAPE_X, 24);
    }

    public void setHudLandscapeX(int x) {
        prefs.edit().putInt(KEY_HUD_LANDSCAPE_X, x).apply();
    }

    public int getHudLandscapeY() {
        return prefs.getInt(KEY_HUD_LANDSCAPE_Y, 48);
    }

    public void setHudLandscapeY(int y) {
        prefs.edit().putInt(KEY_HUD_LANDSCAPE_Y, y).apply();
    }

    // GameSpace

    public boolean isGameSpaceEnabled() {
        return prefs.getBoolean(KEY_GAME_SPACE_ENABLED, false);
    }

    public void setGameSpaceEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_GAME_SPACE_ENABLED, enabled).apply();
    }

    public boolean isGameDrawerSideLeft() {
        return prefs.getBoolean(KEY_GAME_DRAWER_SIDE_LEFT, false);
    }

    public void setGameDrawerSideLeft(boolean left) {
        prefs.edit().putBoolean(KEY_GAME_DRAWER_SIDE_LEFT, left).apply();
    }

    // MinimalLauncher

    public List<String> getLauncherPinnedPackages() {
        String csv = prefs.getString(KEY_LAUNCHER_PINNED_PKGS, "");
        List<String> result = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) {
            return result;
        }
        String[] parts = csv.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    public void setLauncherPinnedPackages(List<String> packages) {
        StringBuilder sb = new StringBuilder();
        if (packages != null) {
            Set<String> seen = new HashSet<>();
            for (String pkg : packages) {
                if (pkg == null) {
                    continue;
                }
                String trimmed = pkg.trim();
                if (!trimmed.isEmpty() && seen.add(trimmed)) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(trimmed);
                }
            }
        }
        prefs.edit().putString(KEY_LAUNCHER_PINNED_PKGS, sb.toString()).apply();
    }

    public boolean isLauncherUseWallpaper() {
        return prefs.getBoolean(KEY_LAUNCHER_USE_WALLPAPER, false);
    }

    public void setLauncherUseWallpaper(boolean useWallpaper) {
        prefs.edit().putBoolean(KEY_LAUNCHER_USE_WALLPAPER, useWallpaper).apply();
    }

    public int getLauncherDimPct() {
        return prefs.getInt(KEY_LAUNCHER_DIM_PCT, 65);
    }

    public void setLauncherDimPct(int dimPct) {
        prefs.edit().putInt(KEY_LAUNCHER_DIM_PCT, clamp(dimPct, 0, 95)).apply();
    }

    public boolean isLauncherShowTelemetry() {
        return prefs.getBoolean(KEY_LAUNCHER_SHOW_TELEMETRY, true);
    }

    public void setLauncherShowTelemetry(boolean show) {
        prefs.edit().putBoolean(KEY_LAUNCHER_SHOW_TELEMETRY, show).apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
