package com.mtkai.nativeui.core;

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
        public final boolean isDark;
        public final int bg;
        public final int surface;
        public final int surfaceElevated;
        public final int border;
        public final int textPrimary;
        public final int textSecondary;
        public final int textMuted;
        public final int accent;
        public final int accentMuted;
        public final int ok;
        public final int warn;
        public final int danger;

        private Palette(
                boolean isDark,
                int bg,
                int surface,
                int surfaceElevated,
                int border,
                int textPrimary,
                int textSecondary,
                int textMuted,
                int accent,
                int accentMuted,
                int ok,
                int warn,
                int danger) {
            this.isDark = isDark;
            this.bg = bg;
            this.surface = surface;
            this.surfaceElevated = surfaceElevated;
            this.border = border;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textMuted = textMuted;
            this.accent = accent;
            this.accentMuted = accentMuted;
            this.ok = ok;
            this.warn = warn;
            this.danger = danger;
        }

        private static final Palette DARK = new Palette(
                true,
                0xFF0E1012,
                0xFF15181C,
                0xFF1D2127,
                0xFF262B33,
                0xFFECEFF2,
                0xFF8B949E,
                0xFF5C646E,
                0xFFE09638,
                0xFF241C12,
                0xFF4EA879,
                0xFFE09638,
                0xFFD9534F
        );

        private static final Palette LIGHT = new Palette(
                false,
                0xFFF4F3EE,
                0xFFFFFFFF,
                0xFFEAE8E1,
                0xFFD8D5CC,
                0xFF141618,
                0xFF5A6068,
                0xFF8A9098,
                0xFFC2761B,
                0xFFF5E9D8,
                0xFF2F855A,
                0xFFC2761B,
                0xFFC53030
        );

        public static Palette dark() {
            return DARK;
        }

        public static Palette light() {
            return LIGHT;
        }

        public static Palette forPrefs(AppPrefs prefs) {
            return (prefs == null || prefs.isDarkTheme()) ? DARK : LIGHT;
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
        boolean isDark = prefs.isDarkTheme();
        boolean lightIcons = !isDark;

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
