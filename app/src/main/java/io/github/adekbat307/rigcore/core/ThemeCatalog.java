package io.github.adekbat307.rigcore.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ThemeCatalog {

    public static final String ID_OBSIDIAN_AMBER = "obsidian_amber";
    public static final String ID_PAPER_AMBER = "paper_amber";
    public static final String ID_OLED_TITANIUM = "oled_titanium";
    public static final String ID_NORDIC_SLATE = "nordic_slate";
    public static final String ID_ESPRESSO_COPPER = "espresso_copper";
    public static final String ID_EINK_MONO = "eink_mono";

    private ThemeCatalog() {
    }

    public enum SurfaceStyle {
        INSTRUMENT("Прибор", "Чёткие 1px грани и инженерная сетка", 10f, 8f, 8f, 14, 1, false, false, true),
        MIUI("MIUI / HyperOS", "Крупные скругления 20dp без рамок и мягкие карточки", 20f, 14f, 22f, 16, 0, false, false, false),
        AOSP("Чистый Android", "Material You: капсульные кнопки и пилюля в навигации", 16f, 20f, 22f, 16, 1, true, false, false),
        COLOROS("ColorOS", "Воздушный акваморфный стиль с акцентными полосами", 18f, 12f, 14f, 16, 1, false, true, false);

        public final String displayName;
        public final String subtitle;
        public final float cardRadiusDp;
        public final float controlRadiusDp;
        public final float segmentRadiusDp;
        public final int sectionPaddingDp;
        public final int borderWidthDp;
        public final boolean navPillIndicator;
        public final boolean accentSectionBar;
        public final boolean uppercaseHeaders;

        SurfaceStyle(
                String displayName,
                String subtitle,
                float cardRadiusDp,
                float controlRadiusDp,
                float segmentRadiusDp,
                int sectionPaddingDp,
                int borderWidthDp,
                boolean navPillIndicator,
                boolean accentSectionBar,
                boolean uppercaseHeaders) {
            this.displayName = displayName;
            this.subtitle = subtitle;
            this.cardRadiusDp = cardRadiusDp;
            this.controlRadiusDp = controlRadiusDp;
            this.segmentRadiusDp = segmentRadiusDp;
            this.sectionPaddingDp = sectionPaddingDp;
            this.borderWidthDp = borderWidthDp;
            this.navPillIndicator = navPillIndicator;
            this.accentSectionBar = accentSectionBar;
            this.uppercaseHeaders = uppercaseHeaders;
        }

        public static SurfaceStyle fromId(String id) {
            if (id == null) return INSTRUMENT;
            String norm = id.trim().toUpperCase();
            if ("SOFT".equals(norm)) return MIUI;
            if ("COMPACT".equals(norm)) return INSTRUMENT;
            try {
                return SurfaceStyle.valueOf(norm);
            } catch (IllegalArgumentException ignored) {
                return INSTRUMENT;
            }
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

    public static final ThemeSpec OBSIDIAN_AMBER = new ThemeSpec(
            ID_OBSIDIAN_AMBER, "Графит · Янтарь", "Базовая приборная тёмная", true,
            0xFF0E1012, 0xFF15181C, 0xFF1D2127, 0xFF262B33,
            0xFFECEFF2, 0xFF8B949E, 0xFF5C646E,
            0xFFE09638, 0xFF241C12, 0xFF0E1012,
            0xFF4EA879, 0xFFE09638, 0xFFD9534F
    );

    public static final ThemeSpec OLED_TITANIUM = new ThemeSpec(
            ID_OLED_TITANIUM, "OLED · Титан", "Чистый чёрный AMOLED", true,
            0xFF000000, 0xFF0B0D10, 0xFF15181E, 0xFF22272F,
            0xFFF2F4F7, 0xFF939BA6, 0xFF5F6874,
            0xFFD4DAE2, 0xFF1B1F26, 0xFF0B0D10,
            0xFF4DA678, 0xFFDCA048, 0xFFD95854
    );

    public static final ThemeSpec NORDIC_SLATE = new ThemeSpec(
            ID_NORDIC_SLATE, "Нордик · Сталь", "Холодный сланец и стальной синий", true,
            0xFF10151B, 0xFF171E26, 0xFF1F2833, 0xFF2B3745,
            0xFFEDF2F7, 0xFF8D9DAE, 0xFF5E6E7E,
            0xFF5B9BD5, 0xFF162535, 0xFF0C1218,
            0xFF4BA686, 0xFFD99B4E, 0xFFD96060
    );

    public static final ThemeSpec ESPRESSO_COPPER = new ThemeSpec(
            ID_ESPRESSO_COPPER, "Эспрессо · Медь", "Тёплый матовый тёмный", true,
            0xFF13100E, 0xFF1C1714, 0xFF251F1B, 0xFF352C26,
            0xFFF3ECE4, 0xFFA6988C, 0xFF73675E,
            0xFFD88450, 0xFF2A1C13, 0xFF13100E,
            0xFF5CA374, 0xFFD89A4B, 0xFFD65A52
    );

    public static final ThemeSpec PAPER_AMBER = new ThemeSpec(
            ID_PAPER_AMBER, "Студия · Бумага", "Тёплая дневная бумага", false,
            0xFFF4F3EE, 0xFFFFFFFF, 0xFFEAE8E1, 0xFFD8D5CC,
            0xFF141618, 0xFF5A6068, 0xFF8A9098,
            0xFFC2761B, 0xFFF5E9D8, 0xFFFFFFFF,
            0xFF2F855A, 0xFFC2761B, 0xFFC53030
    );

    public static final ThemeSpec EINK_MONO = new ThemeSpec(
            ID_EINK_MONO, "Монохром · E-Ink", "Максимальная чёткость без шума", false,
            0xFFF7F7F7, 0xFFFFFFFF, 0xFFEDEDED, 0xFFD0D3D6,
            0xFF111315, 0xFF52565B, 0xFF7E848B,
            0xFF1C1E21, 0xFFE6E8EA, 0xFFFFFFFF,
            0xFF2B7A54, 0xFFB06D19, 0xFFB83232
    );

    private static final List<ThemeSpec> ALL = Collections.unmodifiableList(Arrays.asList(
            OBSIDIAN_AMBER,
            OLED_TITANIUM,
            NORDIC_SLATE,
            ESPRESSO_COPPER,
            PAPER_AMBER,
            EINK_MONO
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
        return OBSIDIAN_AMBER;
    }

    public static ThemeSpec nextAfter(String currentId) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id.equals(currentId)) {
                return ALL.get((i + 1) % ALL.size());
            }
        }
        return OBSIDIAN_AMBER;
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
