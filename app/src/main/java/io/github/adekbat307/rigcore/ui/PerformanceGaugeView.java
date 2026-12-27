package io.github.adekbat307.rigcore.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.HardwareModels;

import java.util.Locale;

/**
 * Analog tachometer / needle gauge inspired by Xiaomi Game Turbo performance cockpit.
 * Renders a 260-degree calibrated dial with SweepGradient arc, glowing hub,
 * physics-smoothed needle, secondary GPU arc, and 3 bottom telemetry badges.
 */
public final class PerformanceGaugeView extends View {

    public static final int MODE_CPU_LOAD = 0;
    public static final int MODE_GPU_LOAD = 1;
    public static final int MODE_FPS = 2;

    private static final float START_ANGLE = 140f;
    private static final float SWEEP_ANGLE = 260f;

    private final ThemeTokens.Palette p;
    private final Paint outerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerArcTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickMajorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickMinorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scaleLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint needleHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeValPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modePillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modePillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF outerRect = new RectF();
    private final RectF innerRect = new RectF();
    private final RectF pillRect = new RectF();
    private final RectF badgeRect = new RectF();
    private final Path needlePath = new Path();
    private final Matrix gradMatrix = new Matrix();
    private SweepGradient cachedArcGradient;
    private float cachedGradCx = -1f;
    private float cachedGradCy = -1f;

    private int needleMode = MODE_CPU_LOAD;
    private float animatedMainNorm = 0f;
    private float animatedSubNorm = 0f;
    private ValueAnimator needleAnimator;

    private int latestFps = 0;
    private int latestRefreshHz = 120;
    private int latestCpuPct = 0;
    private int latestCpuMhz = 0;
    private int latestGpuPct = 0;
    private int latestGpuMhz = 0;
    private float latestBatTempC = 0f;
    private float latestCpuTempC = 0f;
    private float latestWatts = 0f;

    public PerformanceGaugeView(Context ctx, ThemeTokens.Palette palette) {
        super(ctx);
        this.p = palette;

        outerRingPaint.setStyle(Paint.Style.STROKE);
        outerRingPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 1.2f));
        outerRingPaint.setColor(palette.border);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 12f));
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(palette.surfaceElevated);

        activeArcPaint.setStyle(Paint.Style.STROKE);
        activeArcPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 12f));
        activeArcPaint.setStrokeCap(Paint.Cap.ROUND);

        innerArcTrackPaint.setStyle(Paint.Style.STROKE);
        innerArcTrackPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 4.5f));
        innerArcTrackPaint.setStrokeCap(Paint.Cap.ROUND);
        innerArcTrackPaint.setColor(palette.border);

        innerArcPaint.setStyle(Paint.Style.STROKE);
        innerArcPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 4.5f));
        innerArcPaint.setStrokeCap(Paint.Cap.ROUND);
        innerArcPaint.setColor(palette.ok);

        tickMajorPaint.setColor(palette.textSecondary);
        tickMajorPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 2f));
        tickMajorPaint.setStrokeCap(Paint.Cap.ROUND);

        tickMinorPaint.setColor(palette.border);
        tickMinorPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 1.2f));
        tickMinorPaint.setStrokeCap(Paint.Cap.ROUND);

        scaleLabelPaint.setColor(palette.textMuted);
        scaleLabelPaint.setTextSize(ThemeTokens.dpF(ctx, 9.5f));
        scaleLabelPaint.setTypeface(ThemeTokens.monoFont(ctx, false));
        scaleLabelPaint.setTextAlign(Paint.Align.CENTER);

        needleHaloPaint.setStyle(Paint.Style.STROKE);
        needleHaloPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 6f));
        needleHaloPaint.setStrokeCap(Paint.Cap.ROUND);
        needleHaloPaint.setColor((0x33 << 24) | (palette.accent & 0x00FFFFFF));

        needlePaint.setStyle(Paint.Style.FILL);
        needlePaint.setColor(palette.accent);

        hubHaloPaint.setStyle(Paint.Style.FILL);
        hubHaloPaint.setColor((0x2A << 24) | (palette.accent & 0x00FFFFFF));

        hubOuterPaint.setStyle(Paint.Style.FILL);
        hubOuterPaint.setColor(palette.textPrimary);

        hubInnerPaint.setStyle(Paint.Style.FILL);
        hubInnerPaint.setColor(palette.surface);

        valuePaint.setColor(palette.textPrimary);
        valuePaint.setTextSize(ThemeTokens.dpF(ctx, 27f));
        valuePaint.setTypeface(ThemeTokens.monoFont(ctx, true));
        valuePaint.setTextAlign(Paint.Align.CENTER);

        unitPaint.setColor(palette.textSecondary);
        unitPaint.setTextSize(ThemeTokens.dpF(ctx, 10.5f));
        unitPaint.setTypeface(ThemeTokens.monoFont(ctx, false));
        unitPaint.setTextAlign(Paint.Align.CENTER);

        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeBgPaint.setColor(palette.surfaceElevated);

        badgeTitlePaint.setColor(palette.textMuted);
        badgeTitlePaint.setTextSize(ThemeTokens.dpF(ctx, 9f));
        badgeTitlePaint.setTypeface(ThemeTokens.uiFont(ctx, palette, true));
        badgeTitlePaint.setTextAlign(Paint.Align.CENTER);

        badgeValPaint.setColor(palette.textPrimary);
        badgeValPaint.setTextSize(ThemeTokens.dpF(ctx, 12f));
        badgeValPaint.setTypeface(ThemeTokens.monoFont(ctx, true));
        badgeValPaint.setTextAlign(Paint.Align.CENTER);

        modePillBgPaint.setStyle(Paint.Style.FILL);
        modePillBgPaint.setColor(palette.accentMuted);

        modePillTextPaint.setColor(palette.accent);
        modePillTextPaint.setTextSize(ThemeTokens.dpF(ctx, 9.8f));
        modePillTextPaint.setTypeface(ThemeTokens.monoFont(ctx, true));
        modePillTextPaint.setTextAlign(Paint.Align.CENTER);

        setOnClickListener(v -> {
            needleMode = (needleMode + 1) % 3;
            animateToCurrentTargets();
        });
    }

    public void updateSnapshot(HardwareModels.TelemetrySnapshot snap) {
        if (snap == null) return;
        this.latestFps = snap.fps.fps;
        this.latestRefreshHz = Math.max(60, snap.refreshRateHz);
        this.latestCpuPct = Math.max(0, Math.min(100, snap.cpuLoadPct));
        this.latestCpuMhz = snap.cpuPeakMhz;
        this.latestGpuPct = Math.max(0, Math.min(100, snap.gpuLoadPct));
        this.latestGpuMhz = snap.gpuFreqMhz;
        this.latestBatTempC = snap.battery.batteryTempC;
        this.latestCpuTempC = snap.battery.cpuPeakTempC;
        this.latestWatts = snap.battery.watts;
        animateToCurrentTargets();
    }

    private void animateToCurrentTargets() {
        float targetMain;
        float targetSub;
        if (needleMode == MODE_GPU_LOAD) {
            targetMain = latestGpuPct / 100f;
            targetSub = latestCpuPct / 100f;
        } else if (needleMode == MODE_FPS) {
            float cap = Math.max(60f, (float) latestRefreshHz);
            targetMain = Math.max(0f, Math.min(1f, latestFps / cap));
            targetSub = latestCpuPct / 100f;
        } else {
            targetMain = latestCpuPct / 100f;
            targetSub = latestGpuPct / 100f;
        }

        if (needleAnimator != null) {
            needleAnimator.cancel();
        }
        final float fromMain = animatedMainNorm;
        final float fromSub = animatedSubNorm;
        needleAnimator = ValueAnimator.ofFloat(0f, 1f);
        needleAnimator.setDuration(420L);
        needleAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
        needleAnimator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            animatedMainNorm = fromMain + (targetMain - fromMain) * t;
            animatedSubNorm = fromSub + (targetSub - fromSub) * t;
            invalidate();
        });
        needleAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (needleAnimator != null) {
            needleAnimator.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float topMargin = ThemeTokens.dpF(getContext(), 12f);
        float footerReserve = ThemeTokens.dpF(getContext(), 60f);
        float availH = Math.max(84f, h - topMargin - footerReserve);
        float radius = Math.min(w * 0.40f, availH * 0.54f);
        float cy = topMargin + radius + ThemeTokens.dpF(getContext(), 6f);

        // Subtle outer bezel ring
        canvas.drawCircle(cx, cy, radius + ThemeTokens.dpF(getContext(), 9f), outerRingPaint);

        outerRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(outerRect, START_ANGLE, SWEEP_ANGLE, false, trackPaint);

        if (cachedArcGradient == null || Math.abs(cx - cachedGradCx) > 1f || Math.abs(cy - cachedGradCy) > 1f) {
            cachedGradCx = cx;
            cachedGradCy = cy;
            int[] colors = {p.ok, p.accent, p.warn, p.danger};
            float[] stops = {0.0f, 0.36f, 0.58f, 0.72f};
            cachedArcGradient = new SweepGradient(cx, cy, colors, stops);
            gradMatrix.reset();
            gradMatrix.setRotate(START_ANGLE - 4f, cx, cy);
            cachedArcGradient.setLocalMatrix(gradMatrix);
        }
        activeArcPaint.setShader(cachedArcGradient);
        float mainSweep = Math.max(2f, SWEEP_ANGLE * animatedMainNorm);
        canvas.drawArc(outerRect, START_ANGLE, mainSweep, false, activeArcPaint);

        // Inner secondary arc
        float innerR = radius - ThemeTokens.dpF(getContext(), 15f);
        innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
        canvas.drawArc(innerRect, START_ANGLE, SWEEP_ANGLE, false, innerArcTrackPaint);
        float subSweep = Math.max(1f, SWEEP_ANGLE * animatedSubNorm);
        canvas.drawArc(innerRect, START_ANGLE, subSweep, false, innerArcPaint);

        // Calibrated ticks & numeric scale
        float tickOuterR = radius - ThemeTokens.dpF(getContext(), 22f);
        float tickMajorInnerR = tickOuterR - ThemeTokens.dpF(getContext(), 8.5f);
        float tickMinorInnerR = tickOuterR - ThemeTokens.dpF(getContext(), 4.5f);
        float labelR = tickMajorInnerR - ThemeTokens.dpF(getContext(), 11.5f);
        int maxScale = (needleMode == MODE_FPS) ? latestRefreshHz : 100;

        for (int i = 0; i <= 20; i++) {
            float frac = i / 20f;
            double deg = START_ANGLE + SWEEP_ANGLE * frac;
            double rad = Math.toRadians(deg);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            boolean major = (i % 4 == 0);
            float rIn = major ? tickMajorInnerR : tickMinorInnerR;
            canvas.drawLine(
                    cx + cos * rIn, cy + sin * rIn,
                    cx + cos * tickOuterR, cy + sin * tickOuterR,
                    major ? tickMajorPaint : tickMinorPaint
            );
            if (major) {
                int labelVal = Math.round(maxScale * frac);
                float lx = cx + cos * labelR;
                float ly = cy + sin * labelR + ThemeTokens.dpF(getContext(), 3.5f);
                canvas.drawText(String.valueOf(labelVal), lx, ly, scaleLabelPaint);
            }
        }

        // Tapered needle + subtle halo
        int mainColor = animatedMainNorm >= 0.85f ? p.danger
                : (animatedMainNorm >= 0.65f ? p.warn : p.accent);
        double needleDeg = START_ANGLE + SWEEP_ANGLE * animatedMainNorm;
        double needleRad = Math.toRadians(needleDeg);
        double perpRad = needleRad + Math.PI * 0.5;
        float needleLen = radius - ThemeTokens.dpF(getContext(), 16f);
        float tailLen = ThemeTokens.dpF(getContext(), 14f);
        float halfBase = ThemeTokens.dpF(getContext(), 4.2f);

        float tipX = cx + (float) Math.cos(needleRad) * needleLen;
        float tipY = cy + (float) Math.sin(needleRad) * needleLen;
        float tailX = cx - (float) Math.cos(needleRad) * tailLen;
        float tailY = cy - (float) Math.sin(needleRad) * tailLen;
        float sideX = (float) Math.cos(perpRad) * halfBase;
        float sideY = (float) Math.sin(perpRad) * halfBase;

        needleHaloPaint.setColor((0x2C << 24) | (mainColor & 0x00FFFFFF));
        canvas.drawLine(cx, cy, tipX, tipY, needleHaloPaint);

        needlePath.reset();
        needlePath.moveTo(tipX, tipY);
        needlePath.lineTo(cx + sideX, cy + sideY);
        needlePath.lineTo(tailX, tailY);
        needlePath.lineTo(cx - sideX, cy - sideY);
        needlePath.close();

        needlePaint.setColor(mainColor);
        canvas.drawPath(needlePath, needlePaint);

        hubHaloPaint.setColor((0x2E << 24) | (mainColor & 0x00FFFFFF));
        canvas.drawCircle(cx, cy, ThemeTokens.dpF(getContext(), 14f), hubHaloPaint);
        canvas.drawCircle(cx, cy, ThemeTokens.dpF(getContext(), 8.5f), hubOuterPaint);
        canvas.drawCircle(cx, cy, ThemeTokens.dpF(getContext(), 4.0f), hubInnerPaint);

        // Mode pill inside dial
        String modeLabel = needleMode == MODE_GPU_LOAD
                ? "СТРЕЛКА: GPU % (тап)"
                : (needleMode == MODE_FPS ? "СТРЕЛКА: FPS (тап)" : "СТРЕЛКА: CPU % (тап)");
        float pillW = modePillTextPaint.measureText(modeLabel) + ThemeTokens.dpF(getContext(), 16f);
        float pillH = ThemeTokens.dpF(getContext(), 18f);
        float pillY = cy - radius * 0.43f;
        pillRect.set(cx - pillW * 0.5f, pillY - pillH * 0.5f, cx + pillW * 0.5f, pillY + pillH * 0.5f);
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, modePillBgPaint);
        canvas.drawText(modeLabel, cx, pillY + ThemeTokens.dpF(getContext(), 3.4f), modePillTextPaint);

        // Primary digital readout
        String mainText;
        String subUnit;
        if (needleMode == MODE_GPU_LOAD) {
            mainText = latestGpuPct + "%";
            subUnit = (latestGpuMhz > 0 ? ("GPU " + latestGpuMhz + " MHz · ") : "") + "CPU " + latestCpuPct + "%";
        } else if (needleMode == MODE_FPS) {
            mainText = latestFps > 0 ? (latestFps + " FPS") : "— FPS";
            subUnit = "ЭКРАН " + latestRefreshHz + " Hz · CPU " + latestCpuPct + "%";
        } else {
            mainText = latestCpuPct + "%";
            subUnit = (latestFps > 0 ? (latestFps + " FPS · ") : "") + "CPU " + latestCpuMhz + " MHz";
        }

        float valY = cy + radius * 0.55f;
        canvas.drawText(mainText, cx, valY, valuePaint);
        canvas.drawText(subUnit, cx, valY + ThemeTokens.dpF(getContext(), 15f), unitPaint);

        // Bottom 3 cockpit telemetry badges (Battery °C | SoC °C | Watts)
        float badgeH = ThemeTokens.dpF(getContext(), 38f);
        float badgeTop = h - badgeH - ThemeTokens.dpF(getContext(), 4f);
        float gap = ThemeTokens.dpF(getContext(), 8f);
        float padH = ThemeTokens.dpF(getContext(), 4f);
        float badgeW = (w - padH * 2f - gap * 2f) / 3f;
        float corner = ThemeTokens.dpF(getContext(), Math.min(12f, p.style.controlRadiusDp));

        int batCol = latestBatTempC >= 45f ? p.danger : (latestBatTempC >= 41f ? p.warn : p.ok);
        int socCol = latestCpuTempC >= 78f ? p.danger : (latestCpuTempC >= 60f ? p.warn : p.textPrimary);
        int wCol = latestWatts > 0.2f ? p.ok : p.accent;

        drawBadge(canvas, padH, badgeTop, badgeW, badgeH, corner, "АКБ",
                String.format(Locale.US, "%.1f°C", latestBatTempC), batCol);
        drawBadge(canvas, padH + badgeW + gap, badgeTop, badgeW, badgeH, corner, "CPU / SoC",
                String.format(Locale.US, "%.0f°C", latestCpuTempC), socCol);
        drawBadge(canvas, padH + (badgeW + gap) * 2f, badgeTop, badgeW, badgeH, corner, "ПИТАНИЕ",
                String.format(Locale.US, "%+.1f Вт", latestWatts), wCol);
    }

    private void drawBadge(
            Canvas canvas, float left, float top, float w, float h, float radius,
            String title, String val, int valColor) {
        badgeRect.set(left, top, left + w, top + h);
        canvas.drawRoundRect(badgeRect, radius, radius, badgeBgPaint);
        float cx = left + w * 0.5f;
        canvas.drawText(title, cx, top + ThemeTokens.dpF(getContext(), 13f), badgeTitlePaint);
        badgeValPaint.setColor(valColor);
        canvas.drawText(val, cx, top + ThemeTokens.dpF(getContext(), 30f), badgeValPaint);
    }
}
