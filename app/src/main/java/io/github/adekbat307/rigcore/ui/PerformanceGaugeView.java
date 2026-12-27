package io.github.adekbat307.rigcore.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.HardwareModels;

import java.util.Locale;

/**
 * Analog tachometer / needle gauge inspired by Xiaomi Game Turbo performance cockpit.
 * Renders a 260-degree calibrated dial with physics-smoothed needle, secondary GPU arc,
 * and monospace live telemetry readout matching the active RigCore palette.
 */
public final class PerformanceGaugeView extends View {

    public static final int MODE_CPU_LOAD = 0;
    public static final int MODE_GPU_LOAD = 1;
    public static final int MODE_FPS = 2;

    private static final float START_ANGLE = 140f;
    private static final float SWEEP_ANGLE = 260f;

    private final ThemeTokens.Palette p;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerArcTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickMajorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickMinorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scaleLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modePillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modePillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF outerRect = new RectF();
    private final RectF innerRect = new RectF();
    private final RectF pillRect = new RectF();
    private final Path needlePath = new Path();

    private int needleMode = MODE_CPU_LOAD;
    private float animatedMainNorm = 0f; // 0..1
    private float animatedSubNorm = 0f;  // 0..1 (GPU or CPU secondary arc)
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

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 11f));
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(palette.surfaceElevated);

        activeArcPaint.setStyle(Paint.Style.STROKE);
        activeArcPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 11f));
        activeArcPaint.setStrokeCap(Paint.Cap.ROUND);
        activeArcPaint.setColor(palette.accent);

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
        scaleLabelPaint.setTypeface(Typeface.MONOSPACE);
        scaleLabelPaint.setTextAlign(Paint.Align.CENTER);

        needlePaint.setStyle(Paint.Style.FILL);
        needlePaint.setColor(palette.accent);

        hubOuterPaint.setStyle(Paint.Style.FILL);
        hubOuterPaint.setColor(palette.textPrimary);

        hubInnerPaint.setStyle(Paint.Style.FILL);
        hubInnerPaint.setColor(palette.surface);

        valuePaint.setColor(palette.textPrimary);
        valuePaint.setTextSize(ThemeTokens.dpF(ctx, 26f));
        valuePaint.setTypeface(Typeface.MONOSPACE);
        valuePaint.setFakeBoldText(true);
        valuePaint.setTextAlign(Paint.Align.CENTER);

        unitPaint.setColor(palette.textSecondary);
        unitPaint.setTextSize(ThemeTokens.dpF(ctx, 10.5f));
        unitPaint.setTypeface(Typeface.MONOSPACE);
        unitPaint.setTextAlign(Paint.Align.CENTER);

        subPaint.setColor(palette.textSecondary);
        subPaint.setTextSize(ThemeTokens.dpF(ctx, 11f));
        subPaint.setTypeface(Typeface.MONOSPACE);
        subPaint.setTextAlign(Paint.Align.CENTER);

        modePillBgPaint.setStyle(Paint.Style.FILL);
        modePillBgPaint.setColor(palette.accentMuted);

        modePillTextPaint.setColor(palette.accent);
        modePillTextPaint.setTextSize(ThemeTokens.dpF(ctx, 10f));
        modePillTextPaint.setTypeface(Typeface.MONOSPACE);
        modePillTextPaint.setFakeBoldText(true);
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
        float topMargin = ThemeTokens.dpF(getContext(), 14f);
        float footerReserve = ThemeTokens.dpF(getContext(), 44f);
        float availH = Math.max(80f, h - topMargin - footerReserve);
        float radius = Math.min(w * 0.41f, availH * 0.54f);
        float cy = topMargin + radius + ThemeTokens.dpF(getContext(), 4f);

        outerRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

        // 1. Background arc & active arc
        canvas.drawArc(outerRect, START_ANGLE, SWEEP_ANGLE, false, trackPaint);

        int mainColor = animatedMainNorm >= 0.85f ? p.danger
                : (animatedMainNorm >= 0.65f ? p.warn : p.accent);
        activeArcPaint.setColor(mainColor);
        float mainSweep = Math.max(1.5f, SWEEP_ANGLE * animatedMainNorm);
        canvas.drawArc(outerRect, START_ANGLE, mainSweep, false, activeArcPaint);

        // 2. Inner secondary arc (GPU % or CPU %)
        float innerR = radius - ThemeTokens.dpF(getContext(), 14f);
        innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
        canvas.drawArc(innerRect, START_ANGLE, SWEEP_ANGLE, false, innerArcTrackPaint);
        float subSweep = Math.max(1f, SWEEP_ANGLE * animatedSubNorm);
        canvas.drawArc(innerRect, START_ANGLE, subSweep, false, innerArcPaint);

        // 3. Calibrated ticks & numeric scale markers
        float tickOuterR = radius - ThemeTokens.dpF(getContext(), 21f);
        float tickMajorInnerR = tickOuterR - ThemeTokens.dpF(getContext(), 8f);
        float tickMinorInnerR = tickOuterR - ThemeTokens.dpF(getContext(), 4.5f);
        float labelR = tickMajorInnerR - ThemeTokens.dpF(getContext(), 11f);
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

        // 4. Tapered mechanical needle
        double needleDeg = START_ANGLE + SWEEP_ANGLE * animatedMainNorm;
        double needleRad = Math.toRadians(needleDeg);
        double perpRad = needleRad + Math.PI * 0.5;
        float needleLen = radius - ThemeTokens.dpF(getContext(), 17f);
        float tailLen = ThemeTokens.dpF(getContext(), 14f);
        float halfBase = ThemeTokens.dpF(getContext(), 4.2f);

        float tipX = cx + (float) Math.cos(needleRad) * needleLen;
        float tipY = cy + (float) Math.sin(needleRad) * needleLen;
        float tailX = cx - (float) Math.cos(needleRad) * tailLen;
        float tailY = cy - (float) Math.sin(needleRad) * tailLen;
        float sideX = (float) Math.cos(perpRad) * halfBase;
        float sideY = (float) Math.sin(perpRad) * halfBase;

        needlePath.reset();
        needlePath.moveTo(tipX, tipY);
        needlePath.lineTo(cx + sideX, cy + sideY);
        needlePath.lineTo(tailX, tailY);
        needlePath.lineTo(cx - sideX, cy - sideY);
        needlePath.close();

        needlePaint.setColor(mainColor);
        canvas.drawPath(needlePath, needlePaint);

        // Central hub cap
        canvas.drawCircle(cx, cy, ThemeTokens.dpF(getContext(), 8.5f), hubOuterPaint);
        canvas.drawCircle(cx, cy, ThemeTokens.dpF(getContext(), 4.2f), hubInnerPaint);

        // 5. Mode pill at top-center inside dial
        String modeLabel = needleMode == MODE_GPU_LOAD
                ? "СТРЕЛКА: GPU % (тап)"
                : (needleMode == MODE_FPS ? "СТРЕЛКА: FPS (тап)" : "СТРЕЛКА: CPU % (тап)");
        float pillW = modePillTextPaint.measureText(modeLabel) + ThemeTokens.dpF(getContext(), 16f);
        float pillH = ThemeTokens.dpF(getContext(), 18f);
        float pillY = cy - radius * 0.44f;
        pillRect.set(cx - pillW * 0.5f, pillY - pillH * 0.5f, cx + pillW * 0.5f, pillY + pillH * 0.5f);
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, modePillBgPaint);
        canvas.drawText(modeLabel, cx, pillY + ThemeTokens.dpF(getContext(), 3.5f), modePillTextPaint);

        // 6. Primary digital value below hub
        String mainText;
        String subUnit;
        if (needleMode == MODE_GPU_LOAD) {
            mainText = latestGpuPct + "%";
            subUnit = latestGpuMhz > 0 ? ("GPU " + latestGpuMhz + " MHz · CPU " + latestCpuPct + "%") : ("CPU " + latestCpuPct + "%");
        } else if (needleMode == MODE_FPS) {
            mainText = latestFps > 0 ? (latestFps + " FPS") : "— FPS";
            subUnit = "ЭКРАН " + latestRefreshHz + " Hz · CPU " + latestCpuPct + "%";
        } else {
            mainText = latestCpuPct + "%";
            subUnit = (latestFps > 0 ? (latestFps + " FPS · ") : "") + "GPU " + latestGpuPct + "%";
        }

        float valY = cy + radius * 0.56f;
        canvas.drawText(mainText, cx, valY, valuePaint);
        canvas.drawText(subUnit, cx, valY + ThemeTokens.dpF(getContext(), 15f), unitPaint);

        // 7. Bottom cockpit strip (CPU MHz · Temp · Watts)
        String footer = String.format(
                Locale.US,
                "CPU %d MHz  ·  АКБ %.1f°C  ·  SoC %.0f°C  ·  %+.1f Вт",
                latestCpuMhz, latestBatTempC, latestCpuTempC, latestWatts
        );
        canvas.drawText(footer, cx, h - ThemeTokens.dpF(getContext(), 10f), subPaint);
    }
}
