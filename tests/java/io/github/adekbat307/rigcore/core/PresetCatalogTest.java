package io.github.adekbat307.rigcore.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNotNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class PresetCatalogTest {

    private PresetCatalogTest() {
    }

    public static void testStyleTemplatesAreValidAndCoverAllFourOemShells() {
        List<PresetCatalog.StyleTemplate> kits = PresetCatalog.allStyleTemplates();
        assertTrue(kits.size() >= 6);
        Set<String> ids = new HashSet<>();
        Set<ThemeCatalog.SurfaceStyle> shells = new HashSet<>();
        for (PresetCatalog.StyleTemplate kit : kits) {
            assertTrue(ids.add(kit.id));
            assertFalse(kit.name.isEmpty());
            assertFalse(kit.description.isEmpty());
            assertEquals(kit.themeId, ThemeCatalog.byId(kit.themeId).id);
            assertNotNull(kit.surfaceStyle);
            assertNotNull(kit.fontPack);
            shells.add(kit.surfaceStyle);
        }
        assertTrue(shells.contains(ThemeCatalog.SurfaceStyle.INSTRUMENT));
        assertTrue(shells.contains(ThemeCatalog.SurfaceStyle.MIUI));
        assertTrue(shells.contains(ThemeCatalog.SurfaceStyle.AOSP));
        assertTrue(shells.contains(ThemeCatalog.SurfaceStyle.COLOROS));
        assertTrue(shells.contains(ThemeCatalog.SurfaceStyle.GLASS));
        assertEquals("liquid_glass", PresetCatalog.styleTemplateById("liquid_glass").id);
    }

    public static void testIslandTemplatesHaveValidGeometryAndDistinctStyles() {
        List<PresetCatalog.IslandTemplate> presets = PresetCatalog.allIslandTemplates();
        assertTrue(presets.size() >= 6);
        Set<String> ids = new HashSet<>();
        for (PresetCatalog.IslandTemplate p : presets) {
            assertTrue(ids.add(p.id));
            assertFalse(p.name.isEmpty());
            assertTrue(p.widthDp >= 120 && p.widthDp <= 280);
            assertTrue(p.heightDp >= 24 && p.heightDp <= 52);
            assertTrue(p.cornerRadiusDp >= 8 && p.cornerRadiusDp <= 28);
            assertTrue(p.bgAlphaPct >= 75 && p.bgAlphaPct <= 100);
            assertTrue(p.autoHideSec >= 3 && p.autoHideSec <= 12);
            assertTrue(p.borderStrokeDp >= 0 && p.borderStrokeDp <= 2);
            assertTrue(p.textSizeIdx >= 0 && p.textSizeIdx <= 2);
        }
        assertEquals("hyperos_focus", PresetCatalog.islandTemplateById("hyperos_focus").id);
        assertEquals("frost_glass", PresetCatalog.islandTemplateById("frost_glass").id);
        assertEquals("FROST_GLASS", PresetCatalog.islandTemplateById("frost_glass").visualStyle);
    }

    public static void testPhonePresetsCoverBatteryBalanceGamingTurboNightAndCharge() {
        List<PresetCatalog.PhonePreset> presets = PresetCatalog.allPhonePresets();
        assertEquals(6, presets.size());
        Set<String> ids = new HashSet<>();
        for (PresetCatalog.PhonePreset pp : presets) {
            assertTrue(ids.add(pp.id));
            assertFalse(pp.name.isEmpty());
            assertFalse(pp.summary.isEmpty());
            assertTrue(pp.refreshRateHz == 60 || pp.refreshRateHz == 90 || pp.refreshRateHz == 120);
            assertTrue(pp.animScale >= 0.0f && pp.animScale <= 1.5f);
            assertNotNull(pp.thermalProfile);
        }
        PresetCatalog.PhonePreset turbo = PresetCatalog.phonePresetById("turbo_extreme");
        assertEquals(120, turbo.refreshRateHz);
        assertTrue(turbo.clearRam);
        assertTrue(turbo.unlockBrightness);
    }
}
