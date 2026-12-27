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

    public static void testIslandTemplatesHaveValidGeometryAndNoGlassBloat() {
        List<PresetCatalog.IslandTemplate> presets = PresetCatalog.allIslandTemplates();
        assertEquals(5, presets.size());
        Set<String> ids = new HashSet<>();
        for (PresetCatalog.IslandTemplate p : presets) {
            assertTrue(ids.add(p.id));
            assertFalse(p.name.isEmpty());
            assertFalse("FROST_GLASS".equals(p.visualStyle));
            assertTrue(p.widthDp >= 120 && p.widthDp <= 280);
            assertTrue(p.heightDp >= 24 && p.heightDp <= 52);
            assertTrue(p.cornerRadiusDp >= 8 && p.cornerRadiusDp <= 28);
            assertTrue(p.bgAlphaPct >= 75 && p.bgAlphaPct <= 100);
            assertTrue(p.autoHideSec >= 3 && p.autoHideSec <= 12);
            assertTrue(p.borderStrokeDp >= 0 && p.borderStrokeDp <= 2);
            assertTrue(p.textSizeIdx >= 0 && p.textSizeIdx <= 2);
        }
        assertEquals("hyperos_focus", PresetCatalog.islandTemplateById("hyperos_focus").id);
        assertTrue(PresetCatalog.islandTemplateById("hyperos_focus").showIdle);
        assertTrue(PresetCatalog.islandTemplateById("ios_classic").showIdle);
        assertFalse(PresetCatalog.islandTemplateById("stealth_gamer").showIdle);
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
