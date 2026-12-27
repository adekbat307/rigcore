package io.github.adekbat307.rigcore.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class LauncherFilterTest {

    private LauncherFilterTest() {
    }

    public static void testFiltersAndSortsRussianAndLatinApps() {
        List<LauncherFilter.AppEntry> apps = Arrays.asList(
                new LauncherFilter.AppEntry("org.telegram.messenger", "Telegram"),
                new LauncherFilter.AppEntry("com.android.camera", "Камера"),
                new LauncherFilter.AppEntry("com.android.calculator", "Калькулятор"),
                new LauncherFilter.AppEntry("com.zhiliaoapp.musically", "TikTok")
        );

        List<LauncherFilter.AppEntry> all = LauncherFilter.filterAndSort(apps, "");
        assertEquals(4, all.size());
        assertEquals("Telegram", all.get(0).label);
        assertEquals("TikTok", all.get(1).label);

        List<LauncherFilter.AppEntry> ru = LauncherFilter.filterAndSort(apps, "кам");
        assertEquals(1, ru.size());
        assertEquals("Камера", ru.get(0).label);

        List<LauncherFilter.AppEntry> lat = LauncherFilter.filterAndSort(apps, "TEL");
        assertEquals(1, lat.size());
        assertEquals("Telegram", lat.get(0).label);
    }

    public static void testEnforcesMax8PinsAndReorder() {
        List<String> pins = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            pins = LauncherFilter.togglePin(pins, "com.app." + i);
        }
        assertEquals(LauncherFilter.MAX_PINS, pins.size());
        assertFalse(pins.contains("com.app.9"));

        // Toggling existing pin removes it
        pins = LauncherFilter.togglePin(pins, "com.app.2");
        assertEquals(7, pins.size());
        assertFalse(pins.contains("com.app.2"));

        // Moving pin up reorders cleanly
        pins = LauncherFilter.movePinUp(pins, "com.app.3");
        assertEquals("com.app.3", pins.get(0));
        assertTrue(pins.contains("com.app.1"));
    }
}
