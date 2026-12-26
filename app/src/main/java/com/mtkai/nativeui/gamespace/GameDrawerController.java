package com.mtkai.nativeui.gamespace;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mtkai.nativeui.core.AppPrefs;
import com.mtkai.nativeui.core.ThemeTokens;
import com.mtkai.nativeui.hardware.CpuParser;
import com.mtkai.nativeui.hardware.HardwareModels;

import java.util.Locale;

public final class GameDrawerController {

    public interface Actions {
        void onSelectProfile(String cpuPreset);
        void onSelectRefreshHz(int hz);
        void onToggleHud();
        void onToggleHudPassthrough();
        void onToggleBypassCharging();
        void onClearRam();
    }

    private static final int BG_SURFACE = 0xF215181C;
    private static final int BG_ELEVATED = 0xFF1D2127;
    private static final int BORDER = 0xFF262B33;
    private static final int TEXT_PRIMARY = 0xFFECEFF2;
    private static final int TEXT_SECONDARY = 0xFF8B949E;
    private static final int ACCENT = 0xFFE09638;

    private final Context ctx;
    private final AppPrefs prefs;
    private final Actions actions;
    private final WindowManager wm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private View handleView;
    private LinearLayout drawerView;
    private TextView statsView;
    private TextView gameTitleView;
    private TextView hyperStatusView;

    private volatile boolean handleVisible = false;
    private volatile boolean drawerOpen = false;
    private GameModels.GameProfile currentProfile;
    private boolean hyperCoolPaused = false;

    public GameDrawerController(Context ctx, AppPrefs prefs, Actions actions) {
        this.ctx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        this.prefs = prefs;
        this.actions = actions;
        this.wm = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    public void showHandle(GameModels.GameProfile profile, boolean isHyperCoolPaused) {
        this.currentProfile = profile;
        this.hyperCoolPaused = isHyperCoolPaused;
        mainHandler.post(() -> {
            if (wm == null || !Settings.canDrawOverlays(ctx)) {
                return;
            }
            if (handleVisible) {
                return;
            }
            handleView = createHandleView();
            boolean left = prefs.isGameDrawerSideLeft();
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    ThemeTokens.dp(ctx, 14),
                    ThemeTokens.dp(ctx, 56),
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.CENTER_VERTICAL | (left ? Gravity.START : Gravity.END);
            try {
                wm.addView(handleView, lp);
                handleVisible = true;
            } catch (Exception ignored) {
                handleVisible = false;
            }
        });
    }

    public void hideAll() {
        mainHandler.post(() -> {
            closeDrawerLocked();
            if (handleVisible && handleView != null && wm != null) {
                try {
                    wm.removeViewImmediate(handleView);
                } catch (Exception ignored) {
                }
            }
            handleVisible = false;
            handleView = null;
            currentProfile = null;
        });
    }

    public boolean isDrawerOpen() {
        return drawerOpen;
    }

    public void updateTelemetry(HardwareModels.TelemetrySnapshot snap) {
        if (!drawerOpen || snap == null) {
            return;
        }
        mainHandler.post(() -> {
            if (statsView != null) {
                statsView.setText(String.format(
                        Locale.US,
                        "%d FPS  ·  Бат %.1f°C  ·  SoC %.0f°C\n%+.1f W  ·  CPU %dMHz  ·  GPU %dMHz",
                        snap.fps.fps,
                        snap.battery.batteryTempC,
                        snap.battery.cpuPeakTempC,
                        snap.battery.watts,
                        snap.cpuPeakMhz,
                        snap.gpuFreqMhz
                ));
            }
        });
    }

    private View createHandleView() {
        LinearLayout container = new LinearLayout(ctx);
        container.setGravity(Gravity.CENTER);
        View bar = new View(ctx);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0xAAECEFF2);
        gd.setCornerRadius(ThemeTokens.dpF(ctx, 2f));
        bar.setBackground(gd);
        container.addView(bar, new LinearLayout.LayoutParams(ThemeTokens.dp(ctx, 3), ThemeTokens.dp(ctx, 48)));

        final float[] downX = {0f};
        container.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                downX[0] = ev.getRawX();
                return true;
            } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                float dx = ev.getRawX() - downX[0];
                boolean left = prefs.isGameDrawerSideLeft();
                if ((left && dx > 12f) || (!left && dx < -12f) || Math.abs(dx) < 12f) {
                    openDrawerLocked();
                }
                return true;
            }
            return false;
        });
        return container;
    }

    private void openDrawerLocked() {
        if (drawerOpen || wm == null || !Settings.canDrawOverlays(ctx)) {
            return;
        }
        drawerView = buildDrawerView();
        boolean left = prefs.isGameDrawerSideLeft();
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                ThemeTokens.dp(ctx, 260),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.CENTER_VERTICAL | (left ? Gravity.START : Gravity.END);
        lp.x = ThemeTokens.dp(ctx, 8);
        try {
            wm.addView(drawerView, lp);
            drawerOpen = true;
        } catch (Exception ignored) {
            drawerOpen = false;
        }
    }

    private void closeDrawerLocked() {
        if (drawerOpen && drawerView != null && wm != null) {
            try {
                wm.removeViewImmediate(drawerView);
            } catch (Exception ignored) {
            }
        }
        drawerOpen = false;
        drawerView = null;
        statsView = null;
    }

    private LinearLayout buildDrawerView() {
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 14);
        panel.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG_SURFACE);
        bg.setStroke(ThemeTokens.dp(ctx, 1), BORDER);
        bg.setCornerRadius(ThemeTokens.dpF(ctx, 12f));
        panel.setBackground(bg);

        panel.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_OUTSIDE) {
                closeDrawerLocked();
                return true;
            }
            return false;
        });

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        gameTitleView = new TextView(ctx);
        gameTitleView.setText(currentProfile != null ? currentProfile.label : "Game Space");
        gameTitleView.setTextColor(TEXT_PRIMARY);
        gameTitleView.setTextSize(14f);
        gameTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(gameTitleView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = makeChip("Закрыть", v -> closeDrawerLocked());
        header.addView(closeBtn);
        panel.addView(header);

        hyperStatusView = new TextView(ctx);
        hyperStatusView.setText(hyperCoolPaused ? "HyperCool на паузе (вернётся после игры)" : "Игровая сессия активна");
        hyperStatusView.setTextColor(ACCENT);
        hyperStatusView.setTextSize(11f);
        hyperStatusView.setPadding(0, ThemeTokens.dp(ctx, 4), 0, ThemeTokens.dp(ctx, 8));
        panel.addView(hyperStatusView);

        statsView = new TextView(ctx);
        statsView.setTypeface(Typeface.MONOSPACE);
        statsView.setTextColor(TEXT_PRIMARY);
        statsView.setTextSize(11f);
        statsView.setText("— FPS · —°C");
        statsView.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 10));
        panel.addView(statsView);

        panel.addView(makeSectionHeader("ПРОФИЛЬ CPU"));
        LinearLayout profRow = makeRow();
        profRow.addView(makeChip("Эконом", v -> actions.onSelectProfile(CpuParser.PRESET_ECONOMY)));
        profRow.addView(makeChip("Баланс", v -> actions.onSelectProfile(CpuParser.PRESET_BALANCE)));
        profRow.addView(makeChip("Макс", v -> actions.onSelectProfile(CpuParser.PRESET_MAX)));
        panel.addView(profRow);

        panel.addView(makeSectionHeader("ЧАСТОТА ЭКРАНА"));
        LinearLayout hzRow = makeRow();
        hzRow.addView(makeChip("60 Гц", v -> actions.onSelectRefreshHz(60)));
        hzRow.addView(makeChip("90 Гц", v -> actions.onSelectRefreshHz(90)));
        hzRow.addView(makeChip("120 Гц", v -> actions.onSelectRefreshHz(120)));
        panel.addView(hzRow);

        panel.addView(makeSectionHeader("БЫСТРЫЕ ДЕЙСТВИЯ"));
        LinearLayout actRow1 = makeRow();
        actRow1.addView(makeChip("HUD Вкл/Выкл", v -> actions.onToggleHud()));
        actRow1.addView(makeChip("Сквозной HUD", v -> actions.onToggleHudPassthrough()));
        panel.addView(actRow1);

        LinearLayout actRow2 = makeRow();
        actRow2.addView(makeChip("Обход зарядки", v -> actions.onToggleBypassCharging()));
        actRow2.addView(makeChip("Очистить RAM", v -> actions.onClearRam()));
        panel.addView(actRow2);

        return panel;
    }

    private TextView makeSectionHeader(String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(TEXT_SECONDARY);
        tv.setTextSize(10f);
        tv.setLetterSpacing(0.08f);
        tv.setPadding(0, ThemeTokens.dp(ctx, 6), 0, ThemeTokens.dp(ctx, 4));
        return tv;
    }

    private LinearLayout makeRow() {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        return row;
    }

    private TextView makeChip(String text, View.OnClickListener listener) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextSize(11f);
        tv.setMinHeight(ThemeTokens.dp(ctx, 36));
        tv.setGravity(Gravity.CENTER);
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 6);
        tv.setPadding(hp, vp, hp, vp);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(BG_ELEVATED);
        gd.setStroke(ThemeTokens.dp(ctx, 1), BORDER);
        gd.setCornerRadius(ThemeTokens.dpF(ctx, 8f));
        tv.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = ThemeTokens.dp(ctx, 6);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }
}
