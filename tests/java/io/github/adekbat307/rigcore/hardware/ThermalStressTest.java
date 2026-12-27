package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ThermalStressTest {

    private ThermalStressTest() {
    }

    public static void testParseAllThermalZonesFiltersInvalidAndSortsHottestFirst() {
        String raw = ""
                + "mtktsbattery=34200\n"
                + "broken_zero=-274000\n"
                + "too_hot=190000\n"
                + "cpu-little0=46100\n"
                + "cpu-big0=68400\n"
                + "soc-top=53800\n"
                + "bad_line_no_eq\n"
                + "cpu-big0=71200\n"
                + "skin_c=41\n";

        List<ThermalStressEngine.ThermalZone> zones = ThermalStressEngine.parseAllThermalZones(raw);
        assertEquals(5, zones.size());
        assertEquals("cpu-big0", zones.get(0).name);
        assertEquals(71.2, zones.get(0).tempC, 0.05);
        assertEquals("soc-top", zones.get(1).name);
        assertEquals(53.8, zones.get(1).tempC, 0.05);
        assertEquals("cpu-little0", zones.get(2).name);
        assertEquals("skin_c", zones.get(3).name);
        assertEquals(41.0, zones.get(3).tempC, 0.05);
        assertEquals("mtktsbattery", zones.get(4).name);
    }

    public static void testSummarizeStressComputesThrottlingDropAndVerdicts() {
        ThermalStressEngine.StressSummary empty = ThermalStressEngine.summarizeStress(Collections.emptyList());
        assertEquals(0, empty.sampleCount);
        assertEquals(0, empty.throttleDropPct);
        assertEquals("Нет данных", empty.verdict);

        List<ThermalStressEngine.StressSample> stableSamples = Arrays.asList(
                new ThermalStressEngine.StressSample(1, 3350, 52.0f),
                new ThermalStressEngine.StressSample(2, 3350, 56.0f),
                new ThermalStressEngine.StressSample(3, 3300, 60.0f),
                new ThermalStressEngine.StressSample(4, 3250, 62.5f),
                new ThermalStressEngine.StressSample(5, 3200, 64.0f)
        );
        ThermalStressEngine.StressSummary stable = ThermalStressEngine.summarizeStress(stableSamples);
        assertEquals(5, stable.sampleCount);
        assertEquals(3350, stable.initialMhz);
        assertEquals(3200, stable.minMhz);
        assertEquals(64.0, stable.peakTempC, 0.05);
        assertEquals(52.0, stable.startTempC, 0.05);
        assertTrue(stable.throttleDropPct < 8);
        assertEquals("Стабильно", stable.verdict);

        List<ThermalStressEngine.StressSample> heavySamples = Arrays.asList(
                new ThermalStressEngine.StressSample(1, 3350, 50.0f),
                new ThermalStressEngine.StressSample(2, 3350, 64.0f),
                new ThermalStressEngine.StressSample(3, 2900, 74.0f),
                new ThermalStressEngine.StressSample(4, 2400, 81.5f),
                new ThermalStressEngine.StressSample(5, 2200, 83.0f),
                new ThermalStressEngine.StressSample(6, 2200, 82.0f),
                new ThermalStressEngine.StressSample(7, 2100, 82.5f),
                new ThermalStressEngine.StressSample(8, 2100, 82.0f)
        );
        ThermalStressEngine.StressSummary heavy = ThermalStressEngine.summarizeStress(heavySamples);
        assertEquals(3350, heavy.initialMhz);
        assertEquals(2100, heavy.minMhz);
        assertEquals(83.0, heavy.peakTempC, 0.05);
        assertTrue(heavy.throttleDropPct >= 20);
        assertEquals("Сильный троттлинг", heavy.verdict);
    }

    public static void testComputeFreedMbClampsNegativeAndReportsPositiveGain() {
        assertEquals(0L, ThermalStressEngine.computeFreedMb(4200L, 4100L));
        assertEquals(0L, ThermalStressEngine.computeFreedMb(4200L, 4200L));
        assertEquals(640L, ThermalStressEngine.computeFreedMb(3800L, 4440L));
    }

    public static void testManualBypassSafetyGuardsAndRefreshRateValidation() {
        FakeShell fake = new FakeShell(true);

        HardwareModels.BatteryThermalStatus unplugged = new HardwareModels.BatteryThermalStatus(
                75, false, false, 33.0f, -2.1f, -500, 4.0f, 40f, 38f);
        ThermalStressEngine.BypassResult r1 = ThermalStressEngine.setManualBypassCharging(fake, true, unplugged);
        assertFalse(r1.active);
        assertFalse(r1.changed);
        assertTrue(r1.message.contains("заряд"));

        HardwareModels.BatteryThermalStatus lowBat = new HardwareModels.BatteryThermalStatus(
                15, true, true, 33.0f, 10.0f, 2500, 4.0f, 40f, 38f);
        ThermalStressEngine.BypassResult r2 = ThermalStressEngine.setManualBypassCharging(fake, true, lowBat);
        assertFalse(r2.active);
        assertFalse(r2.changed);
        assertTrue(r2.message.contains("20%"));

        HardwareModels.BatteryThermalStatus okBat = new HardwareModels.BatteryThermalStatus(
                65, true, true, 35.0f, 15.0f, 3500, 4.1f, 42f, 40f);
        ThermalStressEngine.BypassResult r3 = ThermalStressEngine.setManualBypassCharging(fake, true, okBat);
        assertTrue(r3.active);
        assertTrue(r3.changed);
        assertTrue(fake.lastCmd.contains("echo 1 > /sys/class/power_supply/battery/input_suspend"));

        ThermalStressEngine.BypassResult r4 = ThermalStressEngine.setManualBypassCharging(fake, false, okBat);
        assertFalse(r4.active);
        assertTrue(r4.changed);
        assertTrue(fake.lastCmd.contains("echo 0 > /sys/class/power_supply/battery/input_suspend"));

        assertFalse(ThermalStressEngine.setDisplayRefreshRate(fake, 75));
        assertTrue(ThermalStressEngine.setDisplayRefreshRate(fake, 120));
        assertTrue(fake.lastCmd.contains("peak_refresh_rate 120.0"));
    }

    private static final class FakeShell implements ShellExecutor {
        private final boolean root;
        String lastCmd = "";

        FakeShell(boolean root) {
            this.root = root;
        }

        @Override
        public boolean isRootAvailable() {
            return root;
        }

        @Override
        public boolean recheckRoot() {
            return root;
        }

        @Override
        public ExecResult exec(String command, long timeoutMs) {
            this.lastCmd = command;
            return new ExecResult(0, "1", "", false);
        }
    }
}
