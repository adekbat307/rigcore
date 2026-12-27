package io.github.adekbat307.rigcore.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ThemeCatalog {

    public static final String ID_ARCH_DARK = "arch_dark";
    public static final String ID_MINT_DARK = "mint_dark";
    public static final String ID_GRUVBOX_DARK = "gruvbox_dark";
    public static final String ID_NORD_DARK = "nord_dark";
    public static final String ID_CATPPUCCIN_MOCHA = "catppuccin_mocha";
    public static final String ID_TTY_OLED = "tty_oled";

    private ThemeCatalog() {
    }

    public enum FontPack {
        JETBRAINS_MONO("JetBrains Mono", "Терминальный моноширинный (OFL)"),
        INTER("Inter", "Чистый Linux-десктоп гротеск (OFL)"),
        SYSTEM("Системный", "Шрифт прошивки Android");

        public final String displayName;
        public final String subtitle;

        FontPack(String displayName, String subtitle) {
            this.displayName = displayName;
            this.subtitle = subtitle;
        }

        public static FontPack fromId(String id) {
            if (id == null) return JETBRAINS_MONO;
            String norm = id.trim().toUpperCase();
            if ("RUBIK".equals(norm)) return INTER;
            try {
                return FontPack.valueOf(norm);
            } catch (IllegalArgumentException ignored) {
                return JETBRAINS_MONO;
            }
        }
    }

    public enum SurfaceStyle {
        TUI("Arch / TUI", "Строгие 3dp рамки 1px в стиле btop / i3 / Hyprland", 3f, 2f, 2f, 12, 1, true),
        GTK("Mint / GTK", "Чистые 7dp окна в стиле Linux Mint-Y / Cinnamon", 7f, 5f, 5f, 14, 1, false);

        public final String displayName;
        public final String subtitle;
        public final float cardRadiusDp;
        public final float controlRadiusDp;
        public final float segmentRadiusDp;
        public final int sectionPaddingDp;
        public final int borderWidthDp;
        public final boolean monospaceUi;

        SurfaceStyle(
                String displayName,
                String subtitle,
                float cardRadiusDp,
                float controlRadiusDp,
                float segmentRadiusDp,
                int sectionPaddingDp,
                int borderWidthDp,
                boolean monospaceUi) {
            this.displayName = displayName;
            this.subtitle = subtitle;
            this.cardRadiusDp = cardRadiusDp;
            this.controlRadiusDp = controlRadiusDp;
            this.segmentRadiusDp = segmentRadiusDp;
            this.sectionPaddingDp = sectionPaddingDp;
            this.borderWidthDp = borderWidthDp;
            this.monospaceUi = monospaceUi;
        }

        public static SurfaceStyle fromId(String id) {
            if (id == null) return TUI;
            String norm = id.trim().toUpperCase();
            if ("GTK".equals(norm) || "MIUI".equals(norm) || "COLOROS".equals(norm) || "AOSP".equals(norm) || "SOFT".equals(norm)) {
                return GTK;
            }
            return TUI;
        }
    }

    public static final class ThemeSpec {
        public final String id;
        public final String displayName;
        public final String subtitle;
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
        public final int accentOnText;
        public final int ok;
        public final int warn;
        public final int danger;

        public ThemeSpec(
                String id,
                String displayName,
                String subtitle,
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
                int accentOnText,
                int ok,
                int warn,
                int danger) {
            this.id = id;
            this.displayName = displayName;
            this.subtitle = subtitle;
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
            this.accentOnText = accentOnText;
            this.ok = ok;
            this.warn = warn;
            this.danger = danger;
        }
    }

    public static final ThemeSpec ARCH_DARK = new ThemeSpec(
            ID_ARCH_DARK, "Arch Linux", "Тёмный графит и фирменный Arch Blue (#1793D1)", true,
            0xFF0E1116, 0xFF151A22, 0xFF1D2430, 0xFF2B3444,
            0xFFE6EDF3, 0xFF8B98A8, 0xFF5D6A7A,
            0xFF1793D1, 0xFF102433, 0xFFFFFFFF,
            0xFF4CA978, 0xFFD99B3E, 0xFFD9534F
    );

    public static final ThemeSpec MINT_DARK = new ThemeSpec(
            ID_MINT_DARK, "Linux Mint-Y", "Тёмный графит и спокойный Mint-Y шалфей", true,
            0xFF191D1F, 0xFF212629, 0xFF2A3034, 0xFF394146,
            0xFFECF0EC, 0xFF96A39B, 0xFF66736B,
            0xFF77B255, 0xFF1E2D1A, 0xFF0F140E,
            0xFF77B255, 0xFFD89D42, 0xFFD95B55
    );

    public static final ThemeSpec GRUVBOX_DARK = new ThemeSpec(
            ID_GRUVBOX_DARK, "Gruvbox Dark", "Классическая терминальная тёплая охра", true,
            0xFF1D2021, 0xFF262626, 0xFF32302F, 0xFF45403D,
            0xFFEBDBB2, 0xFFA89984, 0xFF7C6F64,
            0xFFD79921, 0xFF332814, 0xFF1D2021,
            0xFF98971A, 0xFFD79921, 0xFFCC241D
    );

    public static final ThemeSpec NORD_DARK = new ThemeSpec(
            ID_NORD_DARK, "Nord", "Арктический тёмный сланец и лёд", true,
            0xFF1D222B, 0xFF242B36, 0xFF2E3644, 0xFF3D4759,
            0xFFECEFF4, 0xFF9BA7BA, 0xFF6A778C,
            0xFF88C0D0, 0xFF1E323A, 0xFF141820,
            0xFFA3BE8C, 0xFFEBCB8B, 0xFFBF616A
    );

    public static final ThemeSpec CATPPUCCIN_MOCHA = new ThemeSpec(
            ID_CATPPUCCIN_MOCHA, "Catppuccin Mocha", "Тёмный Linux-рисинг и мягкий сапфир", true,
            0xFF181825, 0xFF1E1E2E, 0xFF28293D, 0xFF3A3C54,
            0xFFCDD6F4, 0xFF9399B2, 0xFF6C7086,
            0xFF89B4FA, 0xFF1E273D, 0xFF11111B,
            0xFFA6E3A1, 0xFFF9E2AF, 0xFFF38BA8
    );

    public static final ThemeSpec TTY_OLED = new ThemeSpec(
            ID_TTY_OLED, "TTY / OLED", "Чистый чёрный AMOLED-терминал", true,
            0xFF000000, 0xFF0A0C0F, 0xFF14181E, 0xFF252B33,
            0xFFF0F3F6, 0xFF919AA6, 0xFF5E6773,
            0xFFD4DAE2, 0xFF1B2027, 0xFF0A0C0F,
            0xFF4DA678, 0xFFDCA048, 0xFFD95854
    );

    private static final List<ThemeSpec> ALL = Collections.unmodifiableList(Arrays.asList(
            ARCH_DARK,
            MINT_DARK,
            GRUVBOX_DARK,
            NORD_DARK,
            CATPPUCCIN_MOCHA,
            TTY_OLED
    ));

    public static List<ThemeSpec> allThemes() {
        return ALL;
    }

    public static ThemeSpec byId(String id) {
        if (id != null) {
            for (ThemeSpec spec : ALL) {
                if (spec.id.equals(id)) {
                    return spec;
                }
            }
        }
        return ARCH_DARK;
    }

    public static ThemeSpec nextAfter(String currentId) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id.equals(currentId)) {
                return ALL.get((i + 1) % ALL.size());
            }
        }
        return ARCH_DARK;
    }

    public static double contrastRatio(int argb1, int argb2) {
        double l1 = relativeLuminance(argb1);
        double l2 = relativeLuminance(argb2);
        double hi = Math.max(l1, l2);
        double lo = Math.min(l1, l2);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double relativeLuminance(int argb) {
        double r = linearize(((argb >> 16) & 0xFF) / 255.0);
        double g = linearize(((argb >> 8) & 0xFF) / 255.0);
        double b = linearize((argb & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearize(double channel) {
        return channel <= 0.03928 ? (channel / 12.92) : Math.pow((channel + 0.055) / 1.055, 2.4);
    }
}
