package io.github.adekbat307.rigcore.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import io.github.adekbat307.rigcore.core.ThemeCatalog;
import io.github.adekbat307.rigcore.core.ThemeTokens;

public final class UiComponents {

    private UiComponents() {
    }

    public static View makeSectionTitle(Context ctx, ThemeTokens.Palette p, String title) {
        if (p.style.accentSectionBar) {
            // ColorOS Aquamorphic section header with vertical accent pill
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ThemeTokens.dp(ctx, 2), ThemeTokens.dp(ctx, 16), 0, ThemeTokens.dp(ctx, 8));

            View bar = new View(ctx);
            bar.setBackground(makeStyledDrawable(ctx, p.accent, p.accent, 0, 2f));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ThemeTokens.dp(ctx, 3), ThemeTokens.dp(ctx, 14));
            blp.rightMargin = ThemeTokens.dp(ctx, 8);
            row.addView(bar, blp);

            TextView tv = new TextView(ctx);
            tv.setText(title);
            tv.setTextColor(p.textPrimary);
            tv.setTextSize(13f);
            tv.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            row.addView(tv);
            return row;
        }

        TextView tv = new TextView(ctx);
        if (p.style == ThemeCatalog.SurfaceStyle.MIUI) {
            tv.setText(title);
            tv.setTextColor(p.textSecondary);
            tv.setTextSize(13f);
            tv.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            tv.setPadding(ThemeTokens.dp(ctx, 6), ThemeTokens.dp(ctx, 18), 0, ThemeTokens.dp(ctx, 8));
        } else if (p.style == ThemeCatalog.SurfaceStyle.AOSP) {
            tv.setText(title);
            tv.setTextColor(p.accent);
            tv.setTextSize(12f);
            tv.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            tv.setLetterSpacing(0.02f);
            tv.setPadding(ThemeTokens.dp(ctx, 4), ThemeTokens.dp(ctx, 16), 0, ThemeTokens.dp(ctx, 7));
        } else {
            tv.setText(title.toUpperCase());
            tv.setTextColor(p.textMuted);
            tv.setTextSize(11f);
            tv.setLetterSpacing(0.08f);
            tv.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            tv.setPadding(ThemeTokens.dp(ctx, 2), ThemeTokens.dp(ctx, 14), 0, ThemeTokens.dp(ctx, 6));
        }
        return tv;
    }

    public static LinearLayout makeSurfaceSection(Context ctx, ThemeTokens.Palette p) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, p.style.sectionPaddingDp);
        box.setPadding(pad, pad, pad, pad);
        if (p.style.isGlass) {
            box.setBackground(makeGlassDrawable(ctx, p, p.style.cardRadiusDp, false));
        } else {
            box.setBackground(makeStyledDrawable(ctx, p.surface, p.border, p.style.borderWidthDp, p.style.cardRadiusDp));
        }
        return box;
    }

    public static GradientDrawable makeGlassDrawable(
            Context ctx,
            ThemeTokens.Palette p,
            float radiusDp,
            boolean elevated) {
        int baseRgb = (elevated ? p.surfaceElevated : p.surface) & 0x00FFFFFF;
        int topAlpha = p.isDark ? (elevated ? 0xB8 : 0xA6) : (elevated ? 0xD2 : 0xBC);
        int botAlpha = p.isDark ? (elevated ? 0x8F : 0x7A) : (elevated ? 0xB0 : 0x9C);
        int topColor = (topAlpha << 24) | baseRgb;
        int botColor = (botAlpha << 24) | baseRgb;
        int rimColor = p.isDark ? 0x3DFFFFFF : 0x99FFFFFF;
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, botColor}
        );
        gd.setStroke(Math.max(1, ThemeTokens.dp(ctx, 1)), rimColor);
        gd.setCornerRadius(ThemeTokens.dpF(ctx, radiusDp));
        return gd;
    }

    public static GradientDrawable makeBorderedDrawable(Context ctx, int fillColor, int borderColor, float radiusDp) {
        return makeStyledDrawable(ctx, fillColor, borderColor, 1, radiusDp);
    }

    public static GradientDrawable makeStyledDrawable(
            Context ctx,
            int fillColor,
            int borderColor,
            int strokeDp,
            float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        if (strokeDp > 0) {
            gd.setStroke(Math.max(1, ThemeTokens.dp(ctx, strokeDp)), borderColor);
        }
        gd.setCornerRadius(ThemeTokens.dpF(ctx, radiusDp));
        return gd;
    }

    public static View makeHairlineDivider(Context ctx, ThemeTokens.Palette p) {
        View v = new View(ctx);
        v.setBackgroundColor(p.border);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, ThemeTokens.dp(ctx, 1))
        );
        lp.topMargin = ThemeTokens.dp(ctx, 8);
        lp.bottomMargin = ThemeTokens.dp(ctx, 8);
        if (p.style == ThemeCatalog.SurfaceStyle.MIUI || p.style == ThemeCatalog.SurfaceStyle.COLOROS) {
            int inset = ThemeTokens.dp(ctx, 6);
            lp.leftMargin = inset;
            lp.rightMargin = inset;
        }
        v.setLayoutParams(lp);
        return v;
    }

    public static TextView makeNoticeBanner(Context ctx, ThemeTokens.Palette p, String text, boolean warn) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        tv.setTextColor(warn ? p.accent : p.textSecondary);
        int hp = ThemeTokens.dp(ctx, 12);
        int vp = ThemeTokens.dp(ctx, 10);
        tv.setPadding(hp, vp, hp, vp);
        int stroke = warn ? 1 : p.style.borderWidthDp;
        tv.setBackground(makeStyledDrawable(ctx, warn ? p.accentMuted : p.surfaceElevated, warn ? p.accent : p.border, stroke, p.style.controlRadiusDp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeTokens.dp(ctx, 10);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView makeButton(Context ctx, ThemeTokens.Palette p, String label, boolean primary, View.OnClickListener onClick) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(13f);
        btn.setTypeface(ThemeTokens.uiFont(ctx, p, true));
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(ThemeTokens.dp(ctx, 44));
        int hp = ThemeTokens.dp(ctx, 14);
        int vp = ThemeTokens.dp(ctx, 10);
        btn.setPadding(hp, vp, hp, vp);
        if (primary) {
            btn.setTextColor(p.accentOnText);
            if (p.style.isGlass) {
                int fill = (0xE6 << 24) | (p.accent & 0x00FFFFFF);
                btn.setBackground(makeStyledDrawable(ctx, fill, 0x55FFFFFF, 1, p.style.controlRadiusDp));
            } else {
                btn.setBackground(makeStyledDrawable(ctx, p.accent, p.accent, 0, p.style.controlRadiusDp));
            }
        } else {
            btn.setTextColor(p.textPrimary);
            if (p.style.isGlass) {
                btn.setBackground(makeGlassDrawable(ctx, p, p.style.controlRadiusDp, true));
            } else {
                btn.setBackground(makeStyledDrawable(ctx, p.surfaceElevated, p.border, p.style.borderWidthDp, p.style.controlRadiusDp));
            }
        }
        btn.setOnClickListener(onClick);
        return btn;
    }

    public static final class SwitchRow {
        public final LinearLayout root;
        public final TextView titleView;
        public final TextView subtitleView;
        public final Switch toggle;

        SwitchRow(LinearLayout root, TextView titleView, TextView subtitleView, Switch toggle) {
            this.root = root;
            this.titleView = titleView;
            this.subtitleView = subtitleView;
            this.toggle = toggle;
        }
    }

    public static SwitchRow makeSwitchRow(
            Context ctx,
            ThemeTokens.Palette p,
            String title,
            String subtitle,
            boolean initialChecked) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ThemeTokens.dp(ctx, 48));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(p.textPrimary);
        t.setTextSize(14f);
        t.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        textCol.addView(t);

        TextView sub = new TextView(ctx);
        sub.setText(subtitle);
        sub.setTextColor(p.textSecondary);
        sub.setTextSize(12f);
        sub.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        sub.setVisibility(subtitle != null && !subtitle.isEmpty() ? View.VISIBLE : View.GONE);
        textCol.addView(sub);

        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(ctx);
        sw.setChecked(initialChecked);
        sw.setMinWidth(ThemeTokens.dp(ctx, 48));
        sw.setMinHeight(ThemeTokens.dp(ctx, 44));
        row.addView(sw);

        row.setOnClickListener(v -> sw.performClick());
        return new SwitchRow(row, t, sub, sw);
    }

    public static final class SegmentedBar {
        public final LinearLayout root;
        private final TextView[] buttons;
        private final Context ctx;
        private final ThemeTokens.Palette p;
        private int selectedIndex = 0;

        public interface OnSelectListener {
            void onSelected(int index);
        }

        public SegmentedBar(Context ctx, ThemeTokens.Palette p, String[] labels, int initialIndex, OnSelectListener listener) {
            this.ctx = ctx;
            this.p = p;
            this.selectedIndex = initialIndex;
            this.root = new LinearLayout(ctx);
            this.root.setOrientation(LinearLayout.HORIZONTAL);
            int pad = ThemeTokens.dp(ctx, 3);
            this.root.setPadding(pad, pad, pad, pad);
            int barFill = p.style == ThemeCatalog.SurfaceStyle.MIUI ? p.surfaceElevated : p.surface;
            if (p.style.isGlass) {
                this.root.setBackground(makeGlassDrawable(ctx, p, p.style.segmentRadiusDp, false));
            } else {
                this.root.setBackground(makeStyledDrawable(ctx, barFill, p.border, p.style.borderWidthDp, p.style.segmentRadiusDp));
            }
            this.buttons = new TextView[labels.length];

            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView btn = new TextView(ctx);
                btn.setText(labels[i]);
                btn.setTextSize(12f);
                btn.setTypeface(ThemeTokens.uiFont(ctx, p, true));
                btn.setGravity(Gravity.CENTER);
                btn.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                btn.setMinHeight(ThemeTokens.dp(ctx, 44));
                btn.setOnClickListener(v -> {
                    setSelected(idx);
                    if (listener != null) {
                        listener.onSelected(idx);
                    }
                });
                this.buttons[i] = btn;
                this.root.addView(btn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            refreshVisuals();
        }

        public void setSelected(int index) {
            if (index >= 0 && index < buttons.length) {
                selectedIndex = index;
                refreshVisuals();
            }
        }

        private void refreshVisuals() {
            float innerRadius = Math.max(5f, p.style.segmentRadiusDp - 2f);
            boolean miuiFilled = (p.style == ThemeCatalog.SurfaceStyle.MIUI);
            for (int i = 0; i < buttons.length; i++) {
                boolean active = (i == selectedIndex);
                if (active && miuiFilled) {
                    buttons[i].setTextColor(p.accentOnText);
                    buttons[i].setBackground(makeStyledDrawable(ctx, p.accent, p.accent, 0, innerRadius));
                } else if (active) {
                    buttons[i].setTextColor(p.accent);
                    buttons[i].setBackground(makeStyledDrawable(ctx, p.accentMuted, p.accent, 1, innerRadius));
                } else {
                    buttons[i].setTextColor(p.textSecondary);
                    buttons[i].setBackground(null);
                }
            }
        }
    }

    public static final class MetricTile {
        public final LinearLayout root;
        public final TextView valueView;
        public final TextView subView;

        public MetricTile(Context ctx, ThemeTokens.Palette p, String label, String initialValue, String initialSub) {
            this.root = new LinearLayout(ctx);
            this.root.setOrientation(LinearLayout.VERTICAL);
            int pad = ThemeTokens.dp(ctx, Math.max(11, p.style.sectionPaddingDp - 2));
            this.root.setPadding(pad, pad, pad, pad);
            if (p.style.isGlass) {
                this.root.setBackground(makeGlassDrawable(ctx, p, p.style.cardRadiusDp, false));
            } else {
                this.root.setBackground(makeStyledDrawable(ctx, p.surface, p.border, p.style.borderWidthDp, p.style.cardRadiusDp));
            }

            TextView lbl = new TextView(ctx);
            lbl.setText(p.style.uppercaseHeaders ? label.toUpperCase() : label);
            lbl.setTextColor(p.textMuted);
            lbl.setTextSize(p.style.uppercaseHeaders ? 10f : 11f);
            lbl.setTypeface(ThemeTokens.uiFont(ctx, p, true));
            lbl.setLetterSpacing(p.style.uppercaseHeaders ? 0.08f : 0.01f);
            this.root.addView(lbl);

            this.valueView = new TextView(ctx);
            this.valueView.setText(initialValue);
            this.valueView.setTextColor(p.textPrimary);
            this.valueView.setTextSize(20f);
            this.valueView.setTypeface(ThemeTokens.monoFont(ctx, true));
            this.valueView.setPadding(0, ThemeTokens.dp(ctx, 4), 0, ThemeTokens.dp(ctx, 2));
            this.root.addView(this.valueView);

            this.subView = new TextView(ctx);
            this.subView.setText(initialSub);
            this.subView.setTextColor(p.textSecondary);
            this.subView.setTextSize(11f);
            this.subView.setTypeface(ThemeTokens.monoFont(ctx, false));
            this.root.addView(this.subView);
        }
    }

    public static final class TelemetryGraphView extends View {
        private static final int CAP = 60;
        private final int[] cpuSeries = new int[CAP];
        private final int[] gpuSeries = new int[CAP];
        private int count = 0;
        private int writeIdx = 0;

        private final ThemeTokens.Palette p;
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cpuPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gpuPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public TelemetryGraphView(Context ctx, ThemeTokens.Palette palette) {
            super(ctx);
            this.p = palette;
            gridPaint.setColor(palette.border);
            gridPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 1f));

            cpuPaint.setColor(palette.accent);
            cpuPaint.setStyle(Paint.Style.STROKE);
            cpuPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 1.75f));
            cpuPaint.setStrokeCap(Paint.Cap.ROUND);
            cpuPaint.setStrokeJoin(Paint.Join.ROUND);

            gpuPaint.setColor(palette.ok);
            gpuPaint.setStyle(Paint.Style.STROKE);
            gpuPaint.setStrokeWidth(ThemeTokens.dpF(ctx, 1.5f));
            gpuPaint.setStrokeCap(Paint.Cap.ROUND);
            gpuPaint.setStrokeJoin(Paint.Join.ROUND);

            textPaint.setColor(palette.textMuted);
            textPaint.setTextSize(ThemeTokens.dpF(ctx, 10f));
            textPaint.setTypeface(ThemeTokens.monoFont(ctx, false));
        }

        public void pushSample(int cpuPct, int gpuPct) {
            cpuSeries[writeIdx] = Math.max(0, Math.min(100, cpuPct));
            gpuSeries[writeIdx] = Math.max(0, Math.min(100, gpuPct));
            writeIdx = (writeIdx + 1) % CAP;
            if (count < CAP) count++;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float padTop = ThemeTokens.dpF(getContext(), 18f);
            float padBot = ThemeTokens.dpF(getContext(), 8f);
            float plotH = Math.max(1f, h - padTop - padBot);

            canvas.drawLine(0f, padTop, w, padTop, gridPaint);
            canvas.drawLine(0f, padTop + plotH * 0.5f, w, padTop + plotH * 0.5f, gridPaint);
            canvas.drawLine(0f, padTop + plotH, w, padTop + plotH, gridPaint);

            canvas.drawText("CPU % (акцент)   GPU % (зелёный)", ThemeTokens.dpF(getContext(), 4f), ThemeTokens.dpF(getContext(), 12f), textPaint);

            if (count < 2) return;
            drawSeries(canvas, cpuSeries, cpuPaint, w, padTop, plotH);
            drawSeries(canvas, gpuSeries, gpuPaint, w, padTop, plotH);
        }

        private void drawSeries(Canvas canvas, int[] buf, Paint paint, int w, float padTop, float plotH) {
            path.reset();
            int start = (writeIdx - count + CAP) % CAP;
            float stepX = (float) w / (float) (count - 1);
            for (int i = 0; i < count; i++) {
                int v = buf[(start + i) % CAP];
                float x = i * stepX;
                float y = padTop + plotH - (v / 100f) * plotH;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            canvas.drawPath(path, paint);
        }
    }
}
