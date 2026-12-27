package io.github.adekbat307.rigcore.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNotNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ReferenceCatalogTest {

    private ReferenceCatalogTest() {
    }

    public static void testCatalogHasComprehensiveDualLevelRussianEntries() {
        List<ReferenceCatalog.DocEntry> all = ReferenceCatalog.allEntries();
        assertTrue(all.size() >= 24, "Reference catalog should cover all subsystems (>=24 entries), got " + all.size());

        Set<String> ids = new HashSet<>();
        Set<ReferenceCatalog.DocCategory> seenCategories = new HashSet<>();
        int experimentalCount = 0;

        for (ReferenceCatalog.DocEntry e : all) {
            assertNotNull(e.id);
            assertFalse(e.id.trim().isEmpty());
            assertTrue(ids.add(e.id), "Duplicate doc entry id: " + e.id);

            assertNotNull(e.category);
            assertTrue(e.category != ReferenceCatalog.DocCategory.ALL, "Entry cannot have category ALL: " + e.id);
            seenCategories.add(e.category);

            assertNotNull(e.risk);
            assertTrue(e.title.length() >= 4, "Short title for " + e.id);
            assertTrue(e.pathOrApi.length() >= 4, "Missing path/API for " + e.id);
            assertTrue(e.whereInApp.length() >= 4, "Missing app location for " + e.id);
            assertTrue(e.simpleText.length() >= 80, "Simple explanation too short for " + e.id);
            assertTrue(e.technicalText.length() >= 120, "Technical explanation too short for " + e.id);
            assertTrue(e.tips.length() >= 20, "Practical tip missing for " + e.id);
            assertFalse(e.simpleText.equals(e.technicalText), "Simple and technical text must differ for " + e.id);

            if (e.risk == ReferenceCatalog.RiskLevel.EXPERIMENTAL) {
                experimentalCount++;
            }
        }

        for (ReferenceCatalog.DocCategory c : ReferenceCatalog.DocCategory.values()) {
            if (c != ReferenceCatalog.DocCategory.ALL) {
                assertTrue(seenCategories.contains(c), "Missing entries for category: " + c);
            }
        }
        assertTrue(experimentalCount >= 8, "Should document >=8 experimental features, got " + experimentalCount);
    }

    public static void testSearchAndCategoryFilterFindTechnicalAndPlainTerms() {
        List<ReferenceCatalog.DocEntry> mglru = ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "mglru");
        assertFalse(mglru.isEmpty(), "Search for mglru must find MGLRU doc");

        List<ReferenceCatalog.DocEntry> uclamp = ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "uclamp");
        assertFalse(uclamp.isEmpty(), "Search for uclamp must find uclamp doc");

        List<ReferenceCatalog.DocEntry> sconfig = ReferenceCatalog.filter(ReferenceCatalog.DocCategory.THERMAL_POWER, "sconfig");
        assertFalse(sconfig.isEmpty(), "Category + query filter must find sconfig");

        List<ReferenceCatalog.DocEntry> bypass = ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "обходная");
        assertFalse(bypass.isEmpty(), "Russian case-insensitive query must find bypass charging");

        assertFalse(ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "writebooster").isEmpty(),
                "Search must find UFS WriteBooster manual entry");
        assertFalse(ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "f2fs").isEmpty(),
                "Search must find F2FS manual entry");
        assertFalse(ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "тач").isEmpty(),
                "Search must find Touch Boost manual entry");
        assertFalse(ReferenceCatalog.filter(ReferenceCatalog.DocCategory.ALL, "compact_memory").isEmpty(),
                "Search must find RAM compaction manual entry");

        List<ReferenceCatalog.DocEntry> expOnly = ReferenceCatalog.filter(ReferenceCatalog.DocCategory.EXPERIMENTAL, "");
        assertTrue(expOnly.size() >= 6, "Experimental category should list experimental articles");
        for (ReferenceCatalog.DocEntry e : expOnly) {
            assertTrue(e.category == ReferenceCatalog.DocCategory.EXPERIMENTAL
                    || e.risk == ReferenceCatalog.RiskLevel.EXPERIMENTAL);
        }
    }
}
