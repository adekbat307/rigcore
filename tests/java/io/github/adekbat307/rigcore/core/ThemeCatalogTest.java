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

    public static void testAllSixCuratedThemesHaveUniqueIdsValidContrastAndZeroSlop() {
        List<ThemeCatalog.ThemeSpec> all = ThemeCatalog.allThemes();
        assertEquals(6, all.size());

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
        assertEquals(4, darkCount);
        assertEquals(2, lightCount);

        assertEquals(ThemeCatalog.ID_OBSIDIAN_AMBER, ThemeCatalog.byId("unknown_id").id);
        assertEquals(ThemeCatalog.ID_OLED_TITANIUM, ThemeCatalog.byId(ThemeCatalog.ID_OLED_TITANIUM).id);
        assertEquals(0xFF000000, ThemeCatalog.byId(ThemeCatalog.ID_OLED_TITANIUM).bg);
    }

    public static void testSurfaceStylesProvideDistinctRadiiAndSpacing() {
        ThemeCatalog.SurfaceStyle inst = ThemeCatalog.SurfaceStyle.fromId("INSTRUMENT");
        ThemeCatalog.SurfaceStyle comp = ThemeCatalog.SurfaceStyle.fromId("COMPACT");
        ThemeCatalog.SurfaceStyle soft = ThemeCatalog.SurfaceStyle.fromId("SOFT");

        assertTrue(comp.cardRadiusDp < inst.cardRadiusDp);
        assertTrue(inst.cardRadiusDp < soft.cardRadiusDp);
        assertTrue(comp.sectionPaddingDp < inst.sectionPaddingDp);
        assertTrue(inst.sectionPaddingDp <= soft.sectionPaddingDp);
        assertEquals(ThemeCatalog.SurfaceStyle.INSTRUMENT, ThemeCatalog.SurfaceStyle.fromId("bad"));
    }
}
