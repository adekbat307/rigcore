package io.github.adekbat307.rigcore.overlay;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.HardwareModels;

public final class OverlayHudController {

    private static final int HUD_BG_RGB = 0x121518;
    private static final int HUD_BORDER = 0xFF2A3038;
    private static final int COLOR_PRIMARY = 0xFFECEFF2;
    private static final int COLOR_SECONDARY = 0xFF8B949E;
    private static final int COLOR_OK = 0xFF4EA879;
    private static final int COLOR_WARN = 0xFFE09638;
    private static final int COLOR_DANGER = 0xFFD9534F;

    private final Context ctx;
    private final AppPrefs prefs;
    private final WindowManager wm;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final HudLayoutMath.FpsRingBuffer fpsHistory = new HudLayoutMath.FpsRingBuffer(60);

    private LinearLayout root;
    private TextView primaryLine;
    private TextView detailLine;
    private FpsSparklineView sparklineView;
    private WindowManager.LayoutParams lp;

    private volatile boolean showing = false;
    private volatile boolean screenOn = true;
    private HardwareModels.TelemetrySnapshot lastSnapshot;

    public OverlayHudController(Context ctx, AppPrefs prefs) {
        this.ctx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        this.prefs = prefs;
        this.wm = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean isShowing() {
        return showing;
    }

    public void show() {
        mainHandler.post(() -> {
            if (showing || wm == null || !Settings.canDrawOverlays(ctx)) {
                return;
            }
            buildView();
            lp = createLayoutParams();
            try {
                wm.addView(root, lp);
                showing = true;
                applyVisualSettingsLocked();
                if (lastSnapshot != null) {
                    renderSnapshotLocked(lastSnapshot);
                }
            } catch (Exception ignored) {
                showing = false;
            }
        });
    }

    public void hide() {
        mainHandler.post(() -> {
            if (!showing || wm == null || root == null) {
                return;
            }
            try {
                wm.removeViewImmediate(root);
            } catch (Exception ignored) {
            }
            showing = false;
            root = null;
        });
    }

    public void updateTelemetry(HardwareModels.TelemetrySnapshot snap) {
        if (snap == null) {
            return;
        }
        this.lastSnapshot = snap;
        if (snap.fps.fps > 0) {
            fpsHistory.push(snap.fps.fps);
        }
        if (!showing || !screenOn) {
            return;
        }
        mainHandler.post(() -> {
            if (showing && root != null) {
                renderSnapshotLocked(snap);
            }
        });
    }

    public void setTouchPassthrough(boolean enabled) {
        prefs.setHudPassthrough(enabled);
        mainHandler.post(() -> {
            if (!showing || lp == null || root == null || wm == null) {
                return;
            }
            if (enabled) {
                lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            } else {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            }
            try {
                wm.updateViewLayout(root, lp);
            } catch (Exception ignored) {
            }
        });
    }

    public void onScreenStateChanged(boolean isScreenOn) {
        this.screenOn = isScreenOn;
        mainHandler.post(() -> {
            if (showing && root != null) {
                root.setVisibility(isScreenOn ? View.VISIBLE : View.GONE);
            }
        });
    }

    public void onConfigurationChanged() {
        mainHandler.post(() -> {
            if (!showing || lp == null || root == null || wm == null) {
                return;
            }
            restoreAndClampSavedPositionLocked();
            try {
                wm.updateViewLayout(root, lp);
            } catch (Exception ignored) {
            }
        });
    }

    public void applySettings() {
        mainHandler.post(() -> {
            if (!showing || root == null) {
                return;
            }
            applyVisualSettingsLocked();
            if (lastSnapshot != null) {
                renderSnapshotLocked(lastSnapshot);
            }
        });
    }

    private void buildView() {
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 6);
        root.setPadding(hp, vp, hp, vp);

        primaryLine = new TextView(ctx);
        primaryLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        primaryLine.setTextColor(COLOR_PRIMARY);
        primaryLine.setText("— FPS · —°C");
        root.addView(primaryLine);

        detailLine = new TextView(ctx);
        detailLine.setTypeface(Typeface.MONOSPACE);
        detailLine.setTextColor(COLOR_SECONDARY);
        detailLine.setPadding(0, ThemeTokens.dp(ctx, 2), 0, 0);
        root.addView(detailLine);

        sparklineView = new FpsSparklineView(ctx, fpsHistory);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ThemeTokens.dp(ctx, 148),
                ThemeTokens.dp(ctx, 32)
        );
        glp.topMargin = ThemeTokens.dp(ctx, 4);
        root.addView(sparklineView, glp);

        final int[] startX = {0};
        final int[] startY = {0};
        final float[] touchX = {0f};
        final float[] touchY = {0f};
        root.setOnTouchListener((v, ev) -> {
            if (prefs.isHudPassthrough() || lp == null || wm == null) {
                return false;
            }
            switch (ev.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX[0] = lp.x;
                    startY[0] = lp.y;
                    touchX[0] = ev.getRawX();
                    touchY[0] = ev.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int nx = startX[0] + Math.round(ev.getRawX() - touchX[0]);
                    int ny = startY[0] + Math.round(ev.getRawY() - touchY[0]);
                    int[] clamped = clampToDisplay(nx, ny, v.getWidth(), v.getHeight());
                    lp.x = clamped[0];
                    lp.y = clamped[1];
                    try {
                        wm.updateViewLayout(root, lp);
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    savePositionForCurrentOrientation(lp.x, lp.y);
                    return true;
                default:
                    return false;
            }
        });
    }

    private WindowManager.LayoutParams createLayoutParams() {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (prefs.isHudPassthrough()) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT
        );
        p.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        boolean landscape = isLandscape();
        int rawX = landscape ? prefs.getHudLandscapeX() : prefs.getHudPortraitX();
        int rawY = landscape ? prefs.getHudLandscapeY() : prefs.getHudPortraitY();
        int[] clamped = clampToDisplay(rawX, rawY, ThemeTokens.dp(ctx, 160), ThemeTokens.dp(ctx, 64));
        p.x = clamped[0];
        p.y = clamped[1];
        return p;
    }

    private void applyVisualSettingsLocked() {
        ThemeTokens.Palette pal = ThemeTokens.Palette.forPrefs(prefs);
        int alpha = Math.round(prefs.getHudAlphaPct() * 255f / 100f);
        int baseRgb = pal.isDark ? (pal.surface & 0x00FFFFFF) : HUD_BG_RGB;
        GradientDrawable bg;
        if (pal.style.isGlass) {
            int topA = Math.min(220, Math.round(alpha * 0.86f));
            int botA = Math.min(235, alpha);
            bg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{(topA << 24) | baseRgb, (botA << 24) | baseRgb}
            );
            bg.setStroke(ThemeTokens.dp(ctx, 1), 0x4DFFFFFF);
            bg.setCornerRadius(ThemeTokens.dpF(ctx, pal.style.controlRadiusDp));
        } else {
            int bgColor = (alpha << 24) | baseRgb;
            bg = new GradientDrawable();
            bg.setColor(bgColor);
            bg.setStroke(ThemeTokens.dp(ctx, 1), pal.isDark ? pal.border : HUD_BORDER);
            bg.setCornerRadius(ThemeTokens.dpF(ctx, pal.style.controlRadiusDp));
        }
        root.setBackground(bg);
        if (lp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (pal.style.isGlass) {
                    lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                    lp.setBlurBehindRadius(28);
                } else {
                    lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                    lp.setBlurBehindRadius(0);
                }
            } catch (Exception ignored) {
            }
        }
        if (sparklineView != null) {
            sparklineView.setPaletteColors(pal.ok, pal.warn, pal.danger, pal.border);
        }

        float primarySp = prefs.getHudTextSizeIdx() == 0 ? 11f : (prefs.getHudTextSizeIdx() == 2 ? 15f : 13f);
        primaryLine.setTextSize(primarySp);
        detailLine.setTextSize(primarySp - 2f);

        String style = prefs.getHudStyle();
        if (AppPrefs.HUD_STYLE_COMPACT.equals(style)) {
            detailLine.setVisibility(View.GONE);
            sparklineView.setVisibility(View.GONE);
        } else if (AppPrefs.HUD_STYLE_TWO_LINE.equals(style)) {
            detailLine.setVisibility(View.VISIBLE);
            sparklineView.setVisibility(View.GONE);
        } else {
            detailLine.setVisibility(View.VISIBLE);
            sparklineView.setVisibility(View.VISIBLE);
        }

        if (lp != null && wm != null) {
            if (prefs.isHudPassthrough()) {
                lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            } else {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            }
            restoreAndClampSavedPositionLocked();
            try {
                wm.updateViewLayout(root, lp);
            } catch (Exception ignored) {
            }
        }
    }

    private void renderSnapshotLocked(HardwareModels.TelemetrySnapshot snap) {
        HudLayoutMath.HudMetricMask mask = buildMask();
        String style = prefs.getHudStyle();
        if (AppPrefs.HUD_STYLE_COMPACT.equals(style)) {
            primaryLine.setText(HudLayoutMath.formatCompactLine(snap, mask));
        } else {
            primaryLine.setText(HudLayoutMath.formatPrimaryLine(snap, mask));
            String detail = HudLayoutMath.formatDetailLine(snap, mask);
            detailLine.setText(detail);
            detailLine.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
        }

        int fps = snap.fps.fps;
        if (snap.battery.batteryTempC >= 45.0f || (fps > 0 && fps < 30)) {
            primaryLine.setTextColor(COLOR_DANGER);
        } else if (snap.battery.batteryTempC >= 41.0f || (fps > 0 && fps < 50)) {
            primaryLine.setTextColor(COLOR_WARN);
        } else {
            primaryLine.setTextColor(COLOR_PRIMARY);
        }

        if (sparklineView.getVisibility() == View.VISIBLE) {
            sparklineView.invalidate();
        }
    }

    private HudLayoutMath.HudMetricMask buildMask() {
        return new HudLayoutMath.HudMetricMask(
                prefs.isHudMetricFps(),
                prefs.isHudMetricBatteryTemp(),
                prefs.isHudMetricCpuTemp(),
                prefs.isHudMetricPowerMw(),
                prefs.isHudMetricCpuFreq(),
                prefs.isHudMetricGpuFreq(),
                prefs.isHudMetricRefreshHz(),
                prefs.isHudMetricRam(),
                prefs.isHudMetricCpuLoad(),
                prefs.isHudMetricGpuLoad(),
                prefs.isHudMetricChargeMa()
        );
    }

    private void restoreAndClampSavedPositionLocked() {
        boolean landscape = isLandscape();
        int savedX = landscape ? prefs.getHudLandscapeX() : prefs.getHudPortraitX();
        int savedY = landscape ? prefs.getHudLandscapeY() : prefs.getHudPortraitY();
        int vw = root != null && root.getWidth() > 0 ? root.getWidth() : ThemeTokens.dp(ctx, 160);
        int vh = root != null && root.getHeight() > 0 ? root.getHeight() : ThemeTokens.dp(ctx, 64);
        int[] clamped = clampToDisplay(savedX, savedY, vw, vh);
        lp.x = clamped[0];
        lp.y = clamped[1];
    }

    private void savePositionForCurrentOrientation(int x, int y) {
        if (isLandscape()) {
            prefs.setHudLandscapeX(x);
            prefs.setHudLandscapeY(y);
        } else {
            prefs.setHudPortraitX(x);
            prefs.setHudPortraitY(y);
        }
    }

    private int[] clampToDisplay(int x, int y, int vw, int vh) {
        int screenW;
        int screenH;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            WindowMetrics metrics = wm.getCurrentWindowMetrics();
            Rect bounds = metrics.getBounds();
            screenW = bounds.width();
            screenH = bounds.height();
        } else {
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
        }
        int topSafe = isLandscape() ? ThemeTokens.dp(ctx, 8) : ThemeTokens.dp(ctx, 36);
        return HudLayoutMath.clampPosition(x, y, vw, vh, screenW, screenH, topSafe);
    }

    private boolean isLandscape() {
        return ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private static final class FpsSparklineView extends View {
        private final HudLayoutMath.FpsRingBuffer buffer;
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private int okColor = COLOR_OK;
        private int warnColor = COLOR_WARN;
        private int dangerColor = COLOR_DANGER;

        FpsSparklineView(Context context, HudLayoutMath.FpsRingBuffer buffer) {
            super(context);
            this.buffer = buffer;
            gridPaint.setColor(0xFF262B33);
            gridPaint.setStrokeWidth(ThemeTokens.dpF(context, 1f));
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(ThemeTokens.dpF(context, 1.5f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setPaletteColors(int ok, int warn, int danger, int grid) {
            this.okColor = ok;
            this.warnColor = warn;
            this.dangerColor = danger;
            this.gridPaint.setColor(grid);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float midY = h * 0.5f;
            canvas.drawLine(0f, midY, w, midY, gridPaint);

            int[] samples = buffer.snapshot();
            if (samples.length < 2) {
                return;
            }
            int maxFps = 60;
            for (int v : samples) {
                if (v > maxFps) {
                    maxFps = v;
                }
            }
            maxFps = Math.max(60, ((maxFps + 29) / 30) * 30);

            int last = samples[samples.length - 1];
            linePaint.setColor(last < 30 ? dangerColor : (last < 50 ? warnColor : okColor));

            path.reset();
            float stepX = (float) w / (float) (samples.length - 1);
            for (int i = 0; i < samples.length; i++) {
                float px = i * stepX;
                float norm = Math.max(0f, Math.min(1f, samples[i] / (float) maxFps));
                float py = h - 3f - norm * (h - 6f);
                if (i == 0) {
                    path.moveTo(px, py);
                } else {
                    path.lineTo(px, py);
                }
            }
            canvas.drawPath(path, linePaint);
        }
    }
}
