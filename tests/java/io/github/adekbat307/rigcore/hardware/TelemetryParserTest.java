package io.github.adekbat307.rigcore.hardware;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class TelemetryParserTest {

    private static final String REAL_FPSGO_SAMPLE =
            "tid\tbufID\t\tname\t\tcurrentFPS\ttargetFPS\tFPS_margin\tsbe_state\tHWUI\tt_gpu\t\tpolicy\n"
            + "14360\t0x15be\taoapp.musically\t101\t\t120\t\t0\t\t1\t\t0\t0\t\t(0,0,1)\n"
            + "19475\t0x4c1300000001\tcom.miui.home\t0\t\t15\t\t0\t\t0\t\t2\t0\t\t(0,0,1)\n"
            + "20484\t0x15be\tndroid.systemui\t0\t\t120\t\t0\t\t1\t\t0\t0\t\t(0,0,1)\n"
            + "14360\t0x36a80000001c\taoapp.musically\t35\t\t120\t\t0\t\t1\t\t1\t-1\t\t(0,0,1)\n"
            + "19468\t0x4c0c00\tADPF\t120\t\t1\t\t0\t\t0\t\t2\t0\t\t(0,0,2)\n"
            + "dfps_ceiling:120\n";

    private static final String ADPF_ONLY_SAMPLE =
            "tid\tbufID\tname\tcurrentFPS\ttargetFPS\n"
            + "20484\t0x15be\tndroid.systemui\t60\t120\n"
            + "19468\t0x4c0c00\tADPF\t90\t90\n";

    private TelemetryParserTest() {
    }

    public static void testParsesRealMt6897FpsgoSelectingActiveApp() {
        HardwareModels.FpsReading r = TelemetryParser.parseFpsgoStatus(REAL_FPSGO_SAMPLE);
        assertEquals(101, r.fps);
        assertEquals(120, r.targetFps);
        assertEquals("aoapp.musically", r.topProcess);
        assertEquals("FPSGO", r.source);

        HardwareModels.FpsReading adpf = TelemetryParser.parseFpsgoStatus(ADPF_ONLY_SAMPLE);
        assertEquals(90, adpf.fps);
        assertEquals("ADPF", adpf.topProcess);

        HardwareModels.FpsReading empty = TelemetryParser.parseFpsgoStatus("");
        assertEquals(0, empty.fps);
    }

    public static void testParsesBatteryWattsSignForChargingAndDischarging() {
        HardwareModels.BatteryThermalStatus chg = TelemetryParser.parseBatteryAndPower(
                "Charging", "23", "428", "4064000", "-7086000", 78.0f, 55.0f
        );
        assertTrue(chg.charging);
        assertEquals(23, chg.levelPct);
        assertTrue(Math.abs(chg.batteryTempC - 42.8f) < 0.05f);
        // +28.80 W while charging
        assertTrue(chg.watts > 28.5f && chg.watts < 29.1f);

        HardwareModels.BatteryThermalStatus dis = TelemetryParser.parseBatteryAndPower(
                "Discharging", "61", "365", "3850000", "1200000", 52.0f, 44.0f
        );
        assertFalse(dis.charging);
        // -4.62 W while discharging
        assertTrue(dis.watts < -4.5f && dis.watts > -4.75f);

        // Idle current 18,000 uA (18 mA) MUST stay ~0.07 W, never inflated to 18 A (72 W)!
        HardwareModels.BatteryThermalStatus idle = TelemetryParser.parseBatteryAndPower(
                "Discharging", "95", "310", "4000000", "18000", 35.0f, 33.0f
        );
        assertTrue(Math.abs(idle.watts) < 0.2f);

        // Bypass charging sets status="Not charging" while USB cable is still plugged ("1")
        HardwareModels.BatteryThermalStatus bypassed = TelemetryParser.parseBatteryAndPower(
                "Not charging", "65", "370", "4050000", "0", "1", 50.0f, 42.0f
        );
        assertFalse(bypassed.charging);
        assertTrue(bypassed.pluggedIn);
    }

    public static void testParsesThermalZonesFilteringInvalidReadings() {
        String zones =
                "gpu-invalid=-274000\n"
                + "crazy-sensor=999000\n"
                + "cpu-big-core7-1=80475\n"
                + "cpu-medium-core5-1=70042\n"
                + "soc-top1=54988\n";
        HardwareModels.ThermalPick pick = TelemetryParser.parseThermalZones(zones);
        assertTrue(Math.abs(pick.cpuPeakC - 80.5f) < 0.2f);
        assertTrue(Math.abs(pick.socTempC - 55.0f) < 0.2f);

        HardwareModels.ThermalPick empty = TelemetryParser.parseThermalZones("broken\n=-274000");
        assertEquals(0.0f, empty.cpuPeakC);
        assertEquals(0.0f, empty.socTempC);
    }

    public static void testParsesBatchedTickAndHandlesCorruptInputSafely() {
        String prevStat = "cpu  1000 0 500 8500 0 0 0\n";
        String batch =
                "===STAT===\ncpu  1250 0 750 9000 0 0 0\n"
                + "===CPU===\n1300000\n3000000\n3350000\n"
                + "===GPU===\n[GPU   OPP]      Index: 10, Freq: 1200000, Volt: 75000, Vsram: 75000\n"
                + "===GPUUTIL===\n48\n"
                + "===FPS===\n" + REAL_FPSGO_SAMPLE
                + "===BAT===\nCharging|23|428|4064000|-7086000\n"
                + "===THM===\ncpu-big-core7-1=72400\nsoc-top1=51200\n"
                + "===MEM===\nMemTotal: 11744051 kB\nMemAvailable: 5242880 kB\n";

        HardwareModels.TelemetrySnapshot snap = TelemetryParser.parseBatchedTick(batch, prevStat, 120, 123456L);
        assertTrue(snap.rootBacked);
        assertEquals(101, snap.fps.fps);
        assertEquals(50, snap.cpuLoadPct);
        assertEquals(3350, snap.cpuPeakMhz);
        assertEquals(1200, snap.gpuFreqMhz);
        assertEquals(48, snap.gpuLoadPct);
        assertEquals(120, snap.refreshRateHz);
        assertEquals(5120L, snap.ramAvailMb);
        assertTrue(snap.battery.watts > 28.0f);
        assertTrue(Math.abs(snap.battery.cpuPeakTempC - 72.4f) < 0.2f);

        HardwareModels.TelemetrySnapshot corrupt = TelemetryParser.parseBatchedTick("not valid", "", 60, 1L);
        assertEquals(0, corrupt.fps.fps);
        assertEquals(0, corrupt.cpuLoadPct);
        assertEquals(60, corrupt.refreshRateHz);
    }
}
