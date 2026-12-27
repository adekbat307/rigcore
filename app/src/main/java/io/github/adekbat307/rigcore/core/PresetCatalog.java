package io.github.adekbat307.rigcore.core;

import io.github.adekbat307.rigcore.hardware.CpuParser;
import io.github.adekbat307.rigcore.hardware.ThermalControlEngine;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Curated 1-tap presets for UI Design Kits, SmartIsland configurations,
 * and full Phone Tuning scenarios (inspired by Encore Tweaks, PerfMTK,
 * HyperBridge, AOSPisland, ColorBlendr and ZeroUI).
 */
public final class PresetCatalog {

    private PresetCatalog() {
    }

    public static final class StyleTemplate {
        public final String id;
        public final String name;
        public final String description;
        public final String themeId;
        public final ThemeCatalog.SurfaceStyle surfaceStyle;
        public final ThemeCatalog.FontPack fontPack;
        public final boolean gaugeMode;

        public StyleTemplate(
                String id,
                String name,
                String description,
                String themeId,
                ThemeCatalog.SurfaceStyle surfaceStyle,
                ThemeCatalog.FontPack fontPack,
                boolean gaugeMode) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.themeId = themeId;
            this.surfaceStyle = surfaceStyle;
            this.fontPack = fontPack;
            this.gaugeMode = gaugeMode;
        }
    }

    public static final class IslandTemplate {
        public final String id;
        public final String name;
        public final String description;
        public final String visualStyle;
        public final String animStyle;
        public final String hyperMode;
        public final boolean splitCutout;
        public final int widthDp;
        public final int heightDp;
        public final int cornerRadiusDp;
        public final int bgAlphaPct;
        public final int borderStrokeDp;
        public final int textSizeIdx;
        public final int autoHideSec;
        public final boolean showIdle;
        public final boolean hideLandscape;

        public IslandTemplate(
                String id,
                String name,
                String description,
                String visualStyle,
                String animStyle,
                String hyperMode,
                boolean splitCutout,
                int widthDp,
                int heightDp,
                int cornerRadiusDp,
                int bgAlphaPct,
                int borderStrokeDp,
                int textSizeIdx,
                int autoHideSec,
                boolean showIdle,
                boolean hideLandscape) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.visualStyle = visualStyle;
            this.animStyle = animStyle;
            this.hyperMode = hyperMode;
            this.splitCutout = splitCutout;
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.cornerRadiusDp = cornerRadiusDp;
            this.bgAlphaPct = bgAlphaPct;
            this.borderStrokeDp = borderStrokeDp;
            this.textSizeIdx = textSizeIdx;
            this.autoHideSec = autoHideSec;
            this.showIdle = showIdle;
            this.hideLandscape = hideLandscape;
        }
    }

    public static final class PhonePreset {
        public final String id;
        public final String name;
        public final String summary;
        public final String cpuPreset;
        public final int refreshRateHz;
        public final ThermalControlEngine.ThermalProfile thermalProfile;
        public final float animScale;
        public final int readAheadKb;
        public final String preferredIoScheduler;
        public final boolean clearRam;
        public final boolean unlockBrightness;
        public final boolean enableBypassIfPlugged;
        public final boolean fpsgoEnable;

        public PhonePreset(
                String id,
                String name,
                String summary,
                String cpuPreset,
                int refreshRateHz,
                ThermalControlEngine.ThermalProfile thermalProfile,
                float animScale,
                int readAheadKb,
                String preferredIoScheduler,
                boolean clearRam,
                boolean unlockBrightness,
                boolean enableBypassIfPlugged,
                boolean fpsgoEnable) {
            this.id = id;
            this.name = name;
            this.summary = summary;
            this.cpuPreset = cpuPreset;
            this.refreshRateHz = refreshRateHz;
            this.thermalProfile = thermalProfile;
            this.animScale = animScale;
            this.readAheadKb = readAheadKb;
            this.preferredIoScheduler = preferredIoScheduler;
            this.clearRam = clearRam;
            this.unlockBrightness = unlockBrightness;
            this.enableBypassIfPlugged = enableBypassIfPlugged;
            this.fpsgoEnable = fpsgoEnable;
        }
    }

    private static final List<StyleTemplate> STYLE_TEMPLATES = Collections.unmodifiableList(Arrays.asList(
            new StyleTemplate(
                    "liquid_glass",
                    "Liquid Glass · Стекло",
                    "Режим стекла (живой Blur обоев) · Полночь/Кобальт · Стрелка · Rubik",
                    ThemeCatalog.ID_MIDNIGHT_COBALT,
                    ThemeCatalog.SurfaceStyle.GLASS,
                    ThemeCatalog.FontPack.RUBIK,
                    true
            ),
            new StyleTemplate(
                    "frost_glass_day",
                    "Frost Glass · Светлое стекло",
                    "Светлое матовое стекло (Blur обоев) · Песчаник · Плитки · Inter",
                    ThemeCatalog.ID_SANDSTONE_DAY,
                    ThemeCatalog.SurfaceStyle.GLASS,
                    ThemeCatalog.FontPack.INTER,
                    false
            ),
            new StyleTemplate(
                    "hyperos_turbo",
                    "HyperOS · Game Turbo",
                    "Оболочка MIUI/HyperOS · Карбон/Рубин · Режим Стрелка · Rubik",
                    ThemeCatalog.ID_CRIMSON_CARBON,
                    ThemeCatalog.SurfaceStyle.MIUI,
                    ThemeCatalog.FontPack.RUBIK,
                    true
            ),
            new StyleTemplate(
                    "hyperos_cobalt",
                    "HyperOS · Полночь",
                    "Оболочка MIUI/HyperOS · Полночь/Кобальт · Плитки · Inter",
                    ThemeCatalog.ID_MIDNIGHT_COBALT,
                    ThemeCatalog.SurfaceStyle.MIUI,
                    ThemeCatalog.FontPack.INTER,
                    false
            ),
            new StyleTemplate(
                    "pixel_material",
                    "Pixel · Material You",
                    "Чистый Android (пилюли M3) · Лес/Шалфей · Плитки · Inter",
                    ThemeCatalog.ID_FOREST_OLIVE,
                    ThemeCatalog.SurfaceStyle.AOSP,
                    ThemeCatalog.FontPack.INTER,
                    false
            ),
            new StyleTemplate(
                    "coloros_oled",
                    "ColorOS · Титан OLED",
                    "ColorOS Aquamorphic · Чистый OLED · Режим Стрелка · Rubik",
                    ThemeCatalog.ID_OLED_TITANIUM,
                    ThemeCatalog.SurfaceStyle.COLOROS,
                    ThemeCatalog.FontPack.RUBIK,
                    true
            ),
            new StyleTemplate(
                    "coloros_day",
                    "ColorOS · Песчаник День",
                    "ColorOS светлый дневной · Песчаник · Плитки · Inter",
                    ThemeCatalog.ID_SANDSTONE_DAY,
                    ThemeCatalog.SurfaceStyle.COLOROS,
                    ThemeCatalog.FontPack.INTER,
                    false
            ),
            new StyleTemplate(
                    "rig_instrument",
                    "RigCore · Приборная панель",
                    "Инженерный 1px стиль · Графит/Янтарь · JetBrains Mono",
                    ThemeCatalog.ID_OBSIDIAN_AMBER,
                    ThemeCatalog.SurfaceStyle.INSTRUMENT,
                    ThemeCatalog.FontPack.JETBRAINS_MONO,
                    false
            )
    ));

    private static final List<IslandTemplate> ISLAND_TEMPLATES = Collections.unmodifiableList(Arrays.asList(
            new IslandTemplate(
                    "frost_glass",
                    "Frost Glass (Стекло Blur)",
                    "Настоящий Android 12+ Blur за пилюлей · Стеклянная грань · Пружина",
                    "FROST_GLASS", "SPRING", "AUTO_YIELD",
                    true, 232, 36, 22, 84, 1, 1, 6, false, true
            ),
            new IslandTemplate(
                    "hyperos_focus",
                    "HyperOS Focus (Крылья)",
                    "Сплит вокруг камеры · Акцентная грань 1dp · Уступает HyperIsland",
                    "ACCENT_RING", "SMOOTH", "AUTO_YIELD",
                    true, 224, 34, 18, 96, 1, 1, 5, false, true
            ),
            new IslandTemplate(
                    "ios_classic",
                    "iOS Classic (Пилюля)",
                    "Монолитная чёрная капсула OLED · Пружинный морфинг · Без рамки",
                    "MINIMAL_EDGE", "SPRING", "AUTO_YIELD",
                    false, 152, 34, 20, 100, 0, 1, 5, false, true
            ),
            new IslandTemplate(
                    "originos_atomic",
                    "OriginOS Atomic (Капсула)",
                    "Широкая матовая капсула 258dp · Пружина · Автоскрытие 8с",
                    "CLASSIC_MATTE", "SPRING", "AUTO_YIELD",
                    true, 258, 38, 22, 95, 1, 1, 8, false, true
            ),
            new IslandTemplate(
                    "material_you",
                    "Material You (AOSP)",
                    "Полупрозрачная капсула 92% · Выраженная акцентная рамка 2dp",
                    "ACCENT_RING", "SMOOTH", "AUTO_YIELD",
                    true, 214, 36, 20, 92, 2, 1, 6, false, true
            ),
            new IslandTemplate(
                    "stealth_gamer",
                    "Геймерский Stealth (OLED)",
                    "Компактный OLED 184×28dp · Быстрая 145мс · Скрыт в играх",
                    "MINIMAL_EDGE", "SNAPPY", "AUTO_YIELD",
                    true, 184, 28, 16, 100, 0, 0, 4, false, true
            ),
            new IslandTemplate(
                    "studio_max",
                    "Максимум информации",
                    "Крупная пилюля 268×42dp · Шрифт L · Всегда видна · Автоскрытие 10с",
                    "ACCENT_RING", "SPRING", "AUTO_YIELD",
                    true, 268, 42, 22, 96, 2, 2, 10, true, false
            )
    ));

    private static final List<PhonePreset> PHONE_PRESETS = Collections.unmodifiableList(Arrays.asList(
            new PhonePreset(
                    "battery_max",
                    "Автономность (Долгий день)",
                    "CPU Эконом · 60 Гц · Термо Сток · Анимации 0.5x · I/O 128 КБ",
                    CpuParser.PRESET_ECONOMY, 60, ThermalControlEngine.ThermalProfile.STOCK,
                    0.5f, 128, "bfq", false, false, false, true
            ),
            new PhonePreset(
                    "daily_balance",
                    "Ежедневный баланс",
                    "CPU Баланс · 120 Гц · Термо Сток · Анимации 0.75x · I/O 256 КБ",
                    CpuParser.PRESET_BALANCE, 120, ThermalControlEngine.ThermalProfile.STOCK,
                    0.75f, 256, "mq-deadline", false, false, false, true
            ),
            new PhonePreset(
                    "cool_gaming",
                    "Холодный гейминг (Стаб. FPS)",
                    "CPU Баланс · 120 Гц · Термо Игровой (sconfig 10) · RAM + I/O 512 КБ",
                    CpuParser.PRESET_BALANCE, 120, ThermalControlEngine.ThermalProfile.GAMING,
                    0.5f, 512, "kyber", true, true, false, true
            ),
            new PhonePreset(
                    "turbo_extreme",
                    "Турбо / Бенчмарк (Макс)",
                    "CPU Макс · 120 Гц · Без лимитов (sconfig 20) · Яркость + RAM + I/O 512 КБ",
                    CpuParser.PRESET_MAX, 120, ThermalControlEngine.ThermalProfile.NO_LIMITS,
                    0.5f, 512, "none", true, true, false, true
            ),
            new PhonePreset(
                    "night_silent",
                    "Ночной / Эко-режим",
                    "CPU Эконом · 60 Гц · Термо Сток · Плавные анимации 1.0x",
                    CpuParser.PRESET_ECONOMY, 60, ThermalControlEngine.ThermalProfile.STOCK,
                    1.0f, 128, "bfq", false, false, false, true
            ),
            new PhonePreset(
                    "cool_charge",
                    "Холодная зарядка (Bypass)",
                    "CPU Эконом · 60 Гц · Термо Сток · Обходная зарядка (при ≥ 20% и кабеле)",
                    CpuParser.PRESET_ECONOMY, 60, ThermalControlEngine.ThermalProfile.STOCK,
                    0.75f, 128, "mq-deadline", false, false, true, true
            )
    ));

    public static List<StyleTemplate> allStyleTemplates() {
        return STYLE_TEMPLATES;
    }

    public static StyleTemplate styleTemplateById(String id) {
        if (id != null) {
            for (StyleTemplate t : STYLE_TEMPLATES) {
                if (t.id.equals(id)) return t;
            }
        }
        return STYLE_TEMPLATES.get(0);
    }

    public static List<IslandTemplate> allIslandTemplates() {
        return ISLAND_TEMPLATES;
    }

    public static IslandTemplate islandTemplateById(String id) {
        if (id != null) {
            for (IslandTemplate t : ISLAND_TEMPLATES) {
                if (t.id.equals(id)) return t;
            }
        }
        return ISLAND_TEMPLATES.get(0);
    }

    public static List<PhonePreset> allPhonePresets() {
        return PHONE_PRESETS;
    }

    public static PhonePreset phonePresetById(String id) {
        if (id != null) {
            for (PhonePreset p : PHONE_PRESETS) {
                if (p.id.equals(id)) return p;
            }
        }
        return PHONE_PRESETS.get(1);
    }
}
