package io.github.adekbat307.rigcore.core;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import io.github.adekbat307.rigcore.R;

public final class ThemeTokens {

    private static volatile Typeface cachedInter;
    private static volatile Typeface cachedRubik;
    private static volatile Typeface cachedMono;

    private ThemeTokens() {
    }

    public static final class Palette {
        public final String themeId;
        public final String displayName;
        public final boolean isDark;
        public final ThemeCatalog.SurfaceStyle style;
        public final ThemeCatalog.FontPack fontPack;
        public final int bg;
        public final int surface;
        public final int surfaceElevated;
        public final int border;
        public final int textPrimary;
        public final int textSecondary;
        public final int textMuted;
        public final int accent;
        public final int accentMuted;
        public final int accentOnText;
        public final int ok;
        public final int warn;
        public final int danger;

        private Palette(ThemeCatalog.ThemeSpec spec, ThemeCatalog.SurfaceStyle style, ThemeCatalog.FontPack fontPack) {
            this.themeId = spec.id;
            this.displayName = spec.displayName;
            this.isDark = spec.isDark;
            this.style = style != null ? style : ThemeCatalog.SurfaceStyle.INSTRUMENT;
            this.fontPack = fontPack != null ? fontPack : ThemeCatalog.FontPack.INTER;
            this.bg = spec.bg;
            this.surface = spec.surface;
            this.surfaceElevated = spec.surfaceElevated;
            this.border = spec.border;
            this.textPrimary = spec.textPrimary;
            this.textSecondary = spec.textSecondary;
            this.textMuted = spec.textMuted;
            this.accent = spec.accent;
            this.accentMuted = spec.accentMuted;
            this.accentOnText = spec.accentOnText;
            this.ok = spec.ok;
            this.warn = spec.warn;
            this.danger = spec.danger;
        }

        public static Palette dark() {
            return new Palette(ThemeCatalog.OBSIDIAN_AMBER, ThemeCatalog.SurfaceStyle.INSTRUMENT, ThemeCatalog.FontPack.INTER);
        }

        public static Palette light() {
            return new Palette(ThemeCatalog.PAPER_AMBER, ThemeCatalog.SurfaceStyle.INSTRUMENT, ThemeCatalog.FontPack.INTER);
        }

        public static Palette forPrefs(AppPrefs prefs) {
            if (prefs == null) {
                return dark();
            }
            ThemeCatalog.ThemeSpec spec = ThemeCatalog.byId(prefs.getThemeId());
            ThemeCatalog.SurfaceStyle st = ThemeCatalog.SurfaceStyle.fromId(prefs.getSurfaceStyle());
            ThemeCatalog.FontPack fp = ThemeCatalog.FontPack.fromId(prefs.getFontPack());
            return new Palette(spec, st, fp);
        }
    }

    public static Typeface uiFont(Context ctx, Palette p, boolean bold) {
        ThemeCatalog.FontPack fp = p != null ? p.fontPack : ThemeCatalog.FontPack.INTER;
        Typeface base = loadFontPack(ctx, fp);
        if (bold) {
            return Typeface.create(base, Typeface.BOLD);
        }
        return base;
    }

    public static Typeface monoFont(Context ctx, boolean bold) {
        Typeface base = loadMono(ctx);
        if (bold) {
            return Typeface.create(base, Typeface.BOLD);
        }
        return base;
    }

    private static Typeface loadFontPack(Context ctx, ThemeCatalog.FontPack fp) {
        if (ctx == null || fp == ThemeCatalog.FontPack.SYSTEM) {
            return Typeface.DEFAULT;
        }
        if (fp == ThemeCatalog.FontPack.JETBRAINS_MONO) {
            return loadMono(ctx);
        }
        if (fp == ThemeCatalog.FontPack.RUBIK) {
            if (cachedRubik == null) {
                try {
                    cachedRubik = ctx.getResources().getFont(R.font.font_rubik);
                } catch (Exception ignored) {
                    cachedRubik = Typeface.DEFAULT;
                }
            }
            return cachedRubik;
        }
        if (cachedInter == null) {
            try {
                cachedInter = ctx.getResources().getFont(R.font.font_inter);
            } catch (Exception ignored) {
                cachedInter = Typeface.DEFAULT;
            }
        }
        return cachedInter;
    }

    private static Typeface loadMono(Context ctx) {
        if (ctx == null) return Typeface.MONOSPACE;
        if (cachedMono == null) {
            try {
                cachedMono = ctx.getResources().getFont(R.font.font_jetbrains_mono);
            } catch (Exception ignored) {
                cachedMono = Typeface.MONOSPACE;
            }
        }
        return cachedMono;
    }

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static float dpF(Context ctx, float dp) {
        return dp * ctx.getResources().getDisplayMetrics().density;
    }

    public static void applyGlassWindowBlur(Activity activity, boolean enabled, int radiusPx) {
        if (activity == null) return;
        Window window = activity.getWindow();
        if (window == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.setBackgroundBlurRadius(Math.max(16, radiusPx));
                    WindowManager.LayoutParams lp = window.getAttributes();
                    lp.setBlurBehindRadius(Math.max(16, radiusPx));
                    window.setAttributes(lp);
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.setBackgroundBlurRadius(0);
                }
            } catch (Exception ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    public static void applyEdgeToEdge(Activity activity, View root) {
        Window window = activity.getWindow();
        AppPrefs prefs = new AppPrefs(activity);
        Palette palette = Palette.forPrefs(prefs);
        boolean lightIcons = !palette.isDark;

        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);

        WindowManager.LayoutParams lp = window.getAttributes();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        window.setAttributes(lp);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightIcons ? mask : 0, mask);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (lightIcons) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }

        if (root != null) {
            final int baseLeft = root.getPaddingLeft();
            final int baseTop = root.getPaddingTop();
            final int baseRight = root.getPaddingRight();
            final int baseBottom = root.getPaddingBottom();

            root.setOnApplyWindowInsetsListener((view, insets) -> {
                int left;
                int top;
                int right;
                int bottom;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    int typeMask = WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.ime();
                    android.graphics.Insets sys = insets.getInsets(typeMask);
                    left = sys.left;
                    top = sys.top;
                    right = sys.right;
                    bottom = sys.bottom;
                } else {
                    left = insets.getSystemWindowInsetLeft();
                    top = insets.getSystemWindowInsetTop();
                    right = insets.getSystemWindowInsetRight();
                    bottom = insets.getSystemWindowInsetBottom();
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
                view.setPadding(
                        baseLeft + left,
                        baseTop + top,
                        baseRight + right,
                        baseBottom + bottom
                );
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    return WindowInsets.CONSUMED;
                }
                return insets.consumeSystemWindowInsets();
            });
            root.requestApplyInsets();
        }
    }
}
