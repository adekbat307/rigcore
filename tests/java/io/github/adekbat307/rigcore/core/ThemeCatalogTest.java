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

    public static void testAllSixLinuxThemesHaveUniqueIdsValidContrastAndZeroSlop() {
        List<ThemeCatalog.ThemeSpec> all = ThemeCatalog.allThemes();
        assertEquals(6, all.size());

        Set<String> ids = new HashSet<>();
        for (ThemeCatalog.ThemeSpec t : all) {
            assertTrue(ids.add(t.id));
            assertNotNull(t.displayName);
            assertFalse(t.displayName.isEmpty());
            assertTrue(t.isDark);

            int[] colors = {t.bg, t.surface, t.surfaceElevated, t.border, t.textPrimary, t.textSecondary, t.accent, t.ok, t.warn, t.danger};
            for (int c : colors) {
                assertFalse(FORBIDDEN.contains(c));
            }
            assertTrue(ThemeCatalog.contrastRatio(t.textPrimary, t.bg) >= 8.5);
            assertTrue(ThemeCatalog.contrastRatio(t.textPrimary, t.surface) >= 7.5);
        }

        assertEquals(ThemeCatalog.ID_ARCH_DARK, ThemeCatalog.byId("unknown_id").id);
        assertEquals(ThemeCatalog.ID_MINT_DARK, ThemeCatalog.byId(ThemeCatalog.ID_MINT_DARK).id);
        assertEquals(ThemeCatalog.ID_TTY_OLED, ThemeCatalog.byId(ThemeCatalog.ID_TTY_OLED).id);
        assertEquals(0xFF000000, ThemeCatalog.byId(ThemeCatalog.ID_TTY_OLED).bg);
    }

    public static void testLinuxLayoutsProvideTuiAndGtkStyles() {
        ThemeCatalog.SurfaceStyle tui = ThemeCatalog.SurfaceStyle.fromId("TUI");
        ThemeCatalog.SurfaceStyle gtk = ThemeCatalog.SurfaceStyle.fromId("GTK");

        assertEquals(2, ThemeCatalog.SurfaceStyle.values().length);
        assertEquals(ThemeCatalog.SurfaceStyle.TUI, tui);
        assertEquals(ThemeCatalog.SurfaceStyle.GTK, gtk);
        assertTrue(tui.cardRadiusDp <= 4f);
        assertTrue(gtk.cardRadiusDp > tui.cardRadiusDp);
        assertTrue(tui.monospaceUi);
        assertFalse(gtk.monospaceUi);

        // Legacy styles migrate safely
        assertEquals(ThemeCatalog.SurfaceStyle.TUI, ThemeCatalog.SurfaceStyle.fromId("GLASS"));
        assertEquals(ThemeCatalog.SurfaceStyle.GTK, ThemeCatalog.SurfaceStyle.fromId("MIUI"));
        assertEquals(ThemeCatalog.SurfaceStyle.TUI, ThemeCatalog.SurfaceStyle.fromId("bad"));
    }
}
