package io.github.adekbat307.rigcore.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNotNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ThemeCatalogTest {

    private static final Set<Integer> FORBIDDEN = new HashSet<>(Arrays.asList(
            0xFF32D74B, 0xFF2BD94E, 0xFF00BCD4, 0xFFA855F7, 0xFF8B5CF6, 0xFF6366F1, 0xFF7C3AED
    ));

    private ThemeCatalogTest() {
    }

    public static void testAllTenCuratedThemesHaveUniqueIdsValidContrastAndZeroSlop() {
        List<ThemeCatalog.ThemeSpec> all = ThemeCatalog.allThemes();
        assertEquals(10, all.size());

        Set<String> ids = new HashSet<>();
        int darkCount = 0;
        int lightCount = 0;
        for (ThemeCatalog.ThemeSpec t : all) {
            assertTrue(ids.add(t.id));
            assertNotNull(t.displayName);
            assertFalse(t.displayName.isEmpty());
            if (t.isDark) darkCount++;
            else lightCount++;

            int[] colors = {t.bg, t.surface, t.surfaceElevated, t.border, t.textPrimary, t.textSecondary, t.accent, t.ok, t.warn, t.danger};
            for (int c : colors) {
                assertFalse(FORBIDDEN.contains(c));
            }
            // Verify high legibility contrast between textPrimary and bg
            assertTrue(ThemeCatalog.contrastRatio(t.textPrimary, t.bg) >= 9.0);
            assertTrue(ThemeCatalog.contrastRatio(t.textPrimary, t.surface) >= 8.0);
        }
        assertEquals(7, darkCount);
        assertEquals(3, lightCount);

        assertEquals(ThemeCatalog.ID_OBSIDIAN_AMBER, ThemeCatalog.byId("unknown_id").id);
        assertEquals(ThemeCatalog.ID_OLED_TITANIUM, ThemeCatalog.byId(ThemeCatalog.ID_OLED_TITANIUM).id);
        assertEquals(0xFF000000, ThemeCatalog.byId(ThemeCatalog.ID_OLED_TITANIUM).bg);
    }

    public static void testSurfaceStylesProvideDistinctOemDesignSystems() {
        ThemeCatalog.SurfaceStyle inst = ThemeCatalog.SurfaceStyle.fromId("INSTRUMENT");
        ThemeCatalog.SurfaceStyle miui = ThemeCatalog.SurfaceStyle.fromId("MIUI");
        ThemeCatalog.SurfaceStyle aosp = ThemeCatalog.SurfaceStyle.fromId("AOSP");
        ThemeCatalog.SurfaceStyle coloros = ThemeCatalog.SurfaceStyle.fromId("COLOROS");
        ThemeCatalog.SurfaceStyle glass = ThemeCatalog.SurfaceStyle.fromId("GLASS");

        assertEquals(5, ThemeCatalog.SurfaceStyle.values().length);
        assertEquals(ThemeCatalog.SurfaceStyle.INSTRUMENT, inst);
        assertEquals(ThemeCatalog.SurfaceStyle.MIUI, miui);
        assertEquals(ThemeCatalog.SurfaceStyle.AOSP, aosp);
        assertEquals(ThemeCatalog.SurfaceStyle.COLOROS, coloros);
        assertEquals(ThemeCatalog.SurfaceStyle.GLASS, glass);

        assertTrue(miui.cardRadiusDp >= 18f);
        assertTrue(miui.borderWidthDp == 0);
        assertTrue(aosp.navPillIndicator);
        assertTrue(aosp.controlRadiusDp >= 18f);
        assertTrue(coloros.accentSectionBar);
        assertTrue(glass.isGlass);
        assertTrue(glass.cardRadiusDp >= 20f);
        assertFalse(inst.isGlass);
        assertTrue(inst.uppercaseHeaders);
        assertFalse(aosp.uppercaseHeaders);

        // Legacy preference values migrate safely
        assertEquals(ThemeCatalog.SurfaceStyle.MIUI, ThemeCatalog.SurfaceStyle.fromId("SOFT"));
        assertEquals(ThemeCatalog.SurfaceStyle.INSTRUMENT, ThemeCatalog.SurfaceStyle.fromId("COMPACT"));
        assertEquals(ThemeCatalog.SurfaceStyle.INSTRUMENT, ThemeCatalog.SurfaceStyle.fromId("bad"));
    }
}
