package io.github.adekbat307.rigcore.core;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

public final class ThemeTokens {

    private ThemeTokens() {
    }

    public static final class Palette {
        public final String themeId;
        public final String displayName;
        public final boolean isDark;
        public final ThemeCatalog.SurfaceStyle style;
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

        private Palette(ThemeCatalog.ThemeSpec spec, ThemeCatalog.SurfaceStyle style) {
            this.themeId = spec.id;
            this.displayName = spec.displayName;
            this.isDark = spec.isDark;
            this.style = style != null ? style : ThemeCatalog.SurfaceStyle.INSTRUMENT;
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
            return new Palette(ThemeCatalog.OBSIDIAN_AMBER, ThemeCatalog.SurfaceStyle.INSTRUMENT);
        }

        public static Palette light() {
            return new Palette(ThemeCatalog.PAPER_AMBER, ThemeCatalog.SurfaceStyle.INSTRUMENT);
        }

        public static Palette forPrefs(AppPrefs prefs) {
            if (prefs == null) {
                return dark();
            }
            ThemeCatalog.ThemeSpec spec = ThemeCatalog.byId(prefs.getThemeId());
            ThemeCatalog.SurfaceStyle st = ThemeCatalog.SurfaceStyle.fromId(prefs.getSurfaceStyle());
            return new Palette(spec, st);
        }
    }

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static float dpF(Context ctx, float dp) {
        return dp * ctx.getResources().getDisplayMetrics().density;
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
