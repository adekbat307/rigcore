package io.github.adekbat307.rigcore.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.adekbat307.rigcore.R;
import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.TelemetryReader;
import io.github.adekbat307.rigcore.ui.MainActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MinimalLauncherActivity extends Activity {

    private AppPrefs prefs;
    private ThemeTokens.Palette palette;
    private TelemetryReader telemetryReader;

    private FrameLayout rootFrame;
    private LinearLayout homeContainer;
    private LinearLayout drawerContainer;
    private TextView clockView;
    private TextView dateView;
    private TextView telemetryLine;
    private LinearLayout pinnedList;
    private EditText searchInput;
    private LinearLayout drawerList;

    private final List<LauncherFilter.AppEntry> allApps = new ArrayList<>();
    private final Map<String, String> labelMap = new HashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private GestureDetector gestureDetector;

    private boolean drawerVisible = false;

    private final Runnable clockAndStatsTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            if (prefs.isLauncherShowTelemetry()) {
                executor.execute(() -> {
                    HardwareModels.TelemetrySnapshot snap = telemetryReader.readSnapshot();
                    mainHandler.post(() -> renderTelemetryLine(snap));
                });
            }
            mainHandler.postDelayed(this, 5000L);
        }
    };

    public static void setLauncherEnabled(Context ctx, boolean enabled) {
        PackageManager pm = ctx.getPackageManager();
        ComponentName cn = new ComponentName(ctx, MinimalLauncherActivity.class);
        pm.setComponentEnabledSetting(
                cn,
                enabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
        );
    }

    public static boolean isLauncherEnabled(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        ComponentName cn = new ComponentName(ctx, MinimalLauncherActivity.class);
        return pm.getComponentEnabledSetting(cn) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new AppPrefs(this);
        setTheme(prefs.isDarkTheme() ? R.style.Theme_RigCore_Launcher : R.style.Theme_RigCore_Launcher_Light);
        super.onCreate(savedInstanceState);
        palette = ThemeTokens.Palette.forPrefs(prefs);
        telemetryReader = new TelemetryReader(this, RootShell.getInstance());

        buildUi();
        setContentView(rootFrame);
        ThemeTokens.applyEdgeToEdge(this, rootFrame);
        ThemeTokens.applyGlassWindowBlur(this, palette.style.isGlass, 56);
        applyBackdrop();

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 != null && e2 != null && (e1.getY() - e2.getY()) > ThemeTokens.dp(MinimalLauncherActivity.this, 60)) {
                    openDrawer();
                    return true;
                }
                return false;
            }
        });
        loadInstalledApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.getThemeId().equals(palette.themeId)
                || !prefs.getSurfaceStyle().equals(palette.style.name())
                || !prefs.getFontPack().equals(palette.fontPack.name())) {
            recreate();
            return;
        }
        applyClockSize();
        applyBackdrop();
        telemetryLine.setVisibility(prefs.isLauncherShowTelemetry() ? View.VISIBLE : View.GONE);
        loadInstalledApps();
        mainHandler.removeCallbacks(clockAndStatsTick);
        mainHandler.post(clockAndStatsTick);
    }

    @Override
    protected void onPause() {
        mainHandler.removeCallbacks(clockAndStatsTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (drawerVisible) {
            closeDrawer();
            return;
        }
        // Launcher stays on home screen
    }

    private void buildUi() {
        rootFrame = new FrameLayout(this);

        homeContainer = new LinearLayout(this);
        homeContainer.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(this, 24);
        homeContainer.setPadding(pad, ThemeTokens.dp(this, 44), pad, ThemeTokens.dp(this, 20));
        homeContainer.setOnTouchListener((v, ev) -> {
            if (gestureDetector != null) {
                gestureDetector.onTouchEvent(ev);
            }
            return false;
        });

        clockView = new TextView(this);
        clockView.setTypeface(ThemeTokens.monoFont(this, true));
        applyClockSize();
        clockView.setTextColor(palette.textPrimary);
        homeContainer.addView(clockView);

        dateView = new TextView(this);
        dateView.setTextSize(14f);
        dateView.setTypeface(ThemeTokens.uiFont(this, palette, false));
        dateView.setTextColor(palette.textSecondary);
        dateView.setPadding(0, ThemeTokens.dp(this, 4), 0, 0);
        homeContainer.addView(dateView);

        telemetryLine = new TextView(this);
        telemetryLine.setTypeface(ThemeTokens.monoFont(this, false));
        telemetryLine.setTextSize(12f);
        telemetryLine.setTextColor(palette.accent);
        telemetryLine.setPadding(0, ThemeTokens.dp(this, 10), 0, ThemeTokens.dp(this, 20));
        telemetryLine.setText("—% · —°C");
        homeContainer.addView(telemetryLine);

        ScrollView pinnedScroll = new ScrollView(this);
        pinnedList = new LinearLayout(this);
        pinnedList.setOrientation(LinearLayout.VERTICAL);
        pinnedScroll.addView(pinnedList);
        homeContainer.addView(pinnedScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        bottomRow.setPadding(0, ThemeTokens.dp(this, 12), 0, 0);

        TextView appsBtn = makeBottomButton("Приложения", v -> openDrawer());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = ThemeTokens.dp(this, 10);
        bottomRow.addView(appsBtn, lp1);

        TextView emBtn = makeBottomButton("RigCore", v -> {
            startActivity(new Intent(this, MainActivity.class));
        });
        bottomRow.addView(emBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        homeContainer.addView(bottomRow);

        drawerContainer = new LinearLayout(this);
        drawerContainer.setOrientation(LinearLayout.VERTICAL);
        drawerContainer.setVisibility(View.GONE);
        drawerContainer.setClickable(true);
        drawerContainer.setFocusable(true);
        drawerContainer.setPadding(ThemeTokens.dp(this, 16), ThemeTokens.dp(this, 16), ThemeTokens.dp(this, 16), ThemeTokens.dp(this, 16));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        searchInput = new EditText(this);
        searchInput.setHint("Поиск приложения...");
        searchInput.setSingleLine(true);
        searchInput.setTextColor(palette.textPrimary);
        searchInput.setHintTextColor(palette.textMuted);
        searchInput.setMinHeight(ThemeTokens.dp(this, 44));
        searchInput.setPadding(ThemeTokens.dp(this, 12), ThemeTokens.dp(this, 8), ThemeTokens.dp(this, 12), ThemeTokens.dp(this, 8));
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(palette.surface);
        searchBg.setStroke(ThemeTokens.dp(this, 1), palette.border);
        searchBg.setCornerRadius(ThemeTokens.dpF(this, palette.style.controlRadiusDp));
        searchInput.setBackground(searchBg);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderDrawerApps(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sLp.rightMargin = ThemeTokens.dp(this, 8);
        searchRow.addView(searchInput, sLp);

        TextView closeBtn = makeBottomButton("Назад", v -> closeDrawer());
        searchRow.addView(closeBtn);
        drawerContainer.addView(searchRow);

        ScrollView drawerScroll = new ScrollView(this);
        drawerList = new LinearLayout(this);
        drawerList.setOrientation(LinearLayout.VERTICAL);
        drawerList.setPadding(0, ThemeTokens.dp(this, 10), 0, ThemeTokens.dp(this, 12));
        drawerScroll.addView(drawerList);
        drawerContainer.addView(drawerScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        rootFrame.addView(homeContainer);
        rootFrame.addView(drawerContainer);
    }

    private void applyClockSize() {
        if (clockView == null) return;
        int idx = prefs.getLauncherClockSizeIdx();
        float sp = idx == 0 ? 38f : (idx == 2 ? 58f : 48f);
        clockView.setTextSize(sp);
    }

    private void applyBackdrop() {
        if (palette.style.isGlass) {
            int alpha = palette.isDark ? 0x7A : 0x94;
            rootFrame.setBackgroundColor((alpha << 24) | (palette.bg & 0x00FFFFFF));
            drawerContainer.setBackgroundColor((0xCC << 24) | (palette.bg & 0x00FFFFFF));
        } else if (prefs.isLauncherUseWallpaper()) {
            int alpha = Math.round(prefs.getLauncherDimPct() * 255f / 100f);
            rootFrame.setBackgroundColor(Color.argb(alpha, 14, 16, 18));
            drawerContainer.setBackgroundColor(Color.argb(Math.max(alpha, 230), 14, 16, 18));
        } else {
            rootFrame.setBackgroundColor(palette.bg);
            drawerContainer.setBackgroundColor(palette.bg);
        }
    }

    private void updateClock() {
        Date now = new Date();
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.US);
        SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE, d MMMM", new Locale("ru", "RU"));
        clockView.setText(timeFmt.format(now));
        String d = dateFmt.format(now);
        if (!d.isEmpty()) {
            d = Character.toUpperCase(d.charAt(0)) + d.substring(1);
        }
        dateView.setText(d);
    }

    private void renderTelemetryLine(HardwareModels.TelemetrySnapshot snap) {
        if (snap == null) return;
        String txt = String.format(
                Locale.US,
                "%d%% · %.1f°C · %d Hz",
                snap.battery.levelPct,
                snap.battery.batteryTempC,
                snap.refreshRateHz
        );
        telemetryLine.setText(txt);
    }

    private void loadInstalledApps() {
        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
            List<LauncherFilter.AppEntry> loaded = new ArrayList<>();
            Map<String, String> map = new HashMap<>();
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (map.containsKey(pkg)) continue;
                CharSequence labelCs = ri.loadLabel(pm);
                String label = labelCs != null ? labelCs.toString() : pkg;
                loaded.add(new LauncherFilter.AppEntry(pkg, label));
                map.put(pkg, label);
            }
            mainHandler.post(() -> {
                allApps.clear();
                allApps.addAll(LauncherFilter.filterAndSort(loaded, ""));
                labelMap.clear();
                labelMap.putAll(map);
                renderPinnedApps();
                if (drawerVisible) {
                    renderDrawerApps(searchInput.getText().toString());
                }
            });
        });
    }

    private void renderPinnedApps() {
        pinnedList.removeAllViews();
        List<String> pins = prefs.getLauncherPinnedPackages();
        if (pins.isEmpty()) {
            TextView hint = new TextView(this);
            hint.setText("Удерживайте приложение в списке, чтобы закрепить его здесь (до 8)");
            hint.setTextColor(palette.textMuted);
            hint.setTextSize(13f);
            pinnedList.addView(hint);
            return;
        }
        for (String pkg : pins) {
            String label = labelMap.getOrDefault(pkg, pkg);
            TextView item = new TextView(this);
            item.setText(label);
            item.setTextColor(palette.textPrimary);
            item.setTextSize(20f);
            item.setMinHeight(ThemeTokens.dp(this, 48));
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setOnClickListener(v -> launchPackage(pkg));
            item.setOnLongClickListener(v -> {
                showPinnedOptions(pkg, label);
                return true;
            });
            pinnedList.addView(item);
        }
    }

    private void renderDrawerApps(String query) {
        drawerList.removeAllViews();
        List<LauncherFilter.AppEntry> filtered = LauncherFilter.filterAndSort(allApps, query);
        List<String> currentPins = prefs.getLauncherPinnedPackages();
        for (LauncherFilter.AppEntry app : filtered) {
            TextView row = new TextView(this);
            boolean pinned = currentPins.contains(app.packageName);
            row.setText(pinned ? (app.label + "  [Закреплено]") : app.label);
            row.setTextColor(pinned ? palette.accent : palette.textPrimary);
            row.setTextSize(16f);
            row.setMinHeight(ThemeTokens.dp(this, 46));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ThemeTokens.dp(this, 4), 0, ThemeTokens.dp(this, 4), 0);
            row.setOnClickListener(v -> {
                closeDrawer();
                launchPackage(app.packageName);
            });
            row.setOnLongClickListener(v -> {
                showDrawerOptions(app.packageName, app.label);
                return true;
            });
            drawerList.addView(row);
        }
    }

    private void openDrawer() {
        drawerVisible = true;
        drawerContainer.setVisibility(View.VISIBLE);
        searchInput.setText("");
        renderDrawerApps("");
        searchInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void closeDrawer() {
        drawerVisible = false;
        drawerContainer.setVisibility(View.GONE);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
    }

    private void showPinnedOptions(String pkg, String label) {
        new AlertDialog.Builder(this)
                .setTitle(label)
                .setItems(new String[]{"Поднять выше", "Открепить", "О приложении"}, (d, which) -> {
                    if (which == 0) {
                        prefs.setLauncherPinnedPackages(LauncherFilter.movePinUp(prefs.getLauncherPinnedPackages(), pkg));
                        renderPinnedApps();
                    } else if (which == 1) {
                        prefs.setLauncherPinnedPackages(LauncherFilter.togglePin(prefs.getLauncherPinnedPackages(), pkg));
                        renderPinnedApps();
                    } else {
                        openAppDetails(pkg);
                    }
                })
                .show();
    }

    private void showDrawerOptions(String pkg, String label) {
        List<String> pins = prefs.getLauncherPinnedPackages();
        boolean isPinned = pins.contains(pkg);
        String pinAction = isPinned ? "Открепить с главного" : "Закрепить на главном";
        new AlertDialog.Builder(this)
                .setTitle(label)
                .setItems(new String[]{pinAction, "О приложении"}, (d, which) -> {
                    if (which == 0) {
                        List<String> updated = LauncherFilter.togglePin(pins, pkg);
                        if (!isPinned && updated.size() == pins.size()) {
                            Toast.makeText(this, "Максимум 8 закреплённых приложений", Toast.LENGTH_SHORT).show();
                        } else {
                            prefs.setLauncherPinnedPackages(updated);
                            renderPinnedApps();
                            renderDrawerApps(searchInput.getText().toString());
                        }
                    } else {
                        openAppDetails(pkg);
                    }
                })
                .show();
    }

    private void launchPackage(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                startActivity(launch);
            }
        } catch (Exception ignored) {
        }
    }

    private void openAppDetails(String pkg) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        startActivity(i);
    }

    private TextView makeBottomButton(String text, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(palette.textPrimary);
        tv.setTextSize(13f);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(ThemeTokens.dp(this, 44));
        int hp = ThemeTokens.dp(this, 14);
        int vp = ThemeTokens.dp(this, 10);
        tv.setPadding(hp, vp, hp, vp);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(palette.surface);
        gd.setStroke(ThemeTokens.dp(this, 1), palette.border);
        gd.setCornerRadius(ThemeTokens.dpF(this, palette.style.controlRadiusDp));
        tv.setBackground(gd);
        tv.setOnClickListener(listener);
        return tv;
    }
}
