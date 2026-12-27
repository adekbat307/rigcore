package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ThermalControlTest {

    private ThermalControlTest() {
    }

    public static void testParsesXiaomiAndGenericThermalState() {
        String raw = ""
                + "mi_thermald=running\n"
                + "thermald=stopped\n"
                + "has_msg=1\n"
                + "sconfig=10\n"
                + "balance_mode=2\n"
                + "max_brightness=0\n"
                + "board_temp=42980\n";

        ThermalControlEngine.ThermalState st = ThermalControlEngine.parseState(raw);
        assertTrue(st.hasThermalMessage);
        assertTrue(st.miThermaldRunning);
        assertFalse(st.thermaldRunning);
        assertEquals(10, st.sconfig);
        assertEquals(2, st.balanceMode);
        assertEquals(0, st.maxBrightnessCap);
        assertEquals(42.98, st.boardTempC, 0.05);
        assertEquals(ThermalControlEngine.ThermalProfile.GAMING, st.inferredProfile);
    }

    public static void testInfersDisabledDaemonAndNoLimitsProfiles() {
        ThermalControlEngine.ThermalState stopped = ThermalControlEngine.parseState(
                "mi_thermald=stopped\nthermald=stopped\nhas_msg=1\nsconfig=20\nbalance_mode=2\nmax_brightness=0\nboard_temp=38000\n"
        );
        assertEquals(ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS, stopped.inferredProfile);

        ThermalControlEngine.ThermalState nolim = ThermalControlEngine.parseState(
                "mi_thermald=running\nthermald=running\nhas_msg=1\nsconfig=20\nbalance_mode=2\nmax_brightness=0\nboard_temp=39000\n"
        );
        assertEquals(ThermalControlEngine.ThermalProfile.NO_LIMITS, nolim.inferredProfile);

        ThermalControlEngine.ThermalState stock = ThermalControlEngine.parseState(
                "mi_thermald=running\nthermald=running\nhas_msg=1\nsconfig=0\nbalance_mode=0\nmax_brightness=0\nboard_temp=35000\n"
        );
        assertEquals(ThermalControlEngine.ThermalProfile.STOCK, stock.inferredProfile);
    }

    public static void testSafetyFallbackTriggersOnlyOnHighTemperatureWithGuardEnabled() {
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                44.0f, 80.0f, ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS, true));
        assertTrue(ThermalControlEngine.shouldTriggerSafetyFallback(
                47.2f, 70.0f, ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS, true));
        assertTrue(ThermalControlEngine.shouldTriggerSafetyFallback(
                41.0f, 96.5f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true));
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                49.0f, 99.0f, ThermalControlEngine.ThermalProfile.STOCK, true));
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                49.0f, 99.0f, ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS, false));
    }

    public static void testSafetyFallbackRespectsCustomBatteryThresholdAndOffState() {
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                47.5f, 82.0f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true, 50.0f, 96.0f));
        assertTrue(ThermalControlEngine.shouldTriggerSafetyFallback(
                50.1f, 82.0f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true, 50.0f, 96.0f));
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                53.0f, 88.0f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true, 54.0f, 96.0f));
        assertTrue(ThermalControlEngine.shouldTriggerSafetyFallback(
                54.0f, 88.0f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true, 54.0f, 96.0f));
        assertFalse(ThermalControlEngine.shouldTriggerSafetyFallback(
                58.0f, 99.0f, ThermalControlEngine.ThermalProfile.NO_LIMITS, true, 0.0f, 96.0f));
    }

    public static void testApplyProfilesIssuesExpectedRootCommands() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override public ExecResult exec(String command, long timeoutMs) {
                cmds.add(command);
                return new ExecResult(0, "ok", "", false);
            }
            @Override public boolean isRootAvailable() { return true; }
            @Override public boolean recheckRoot() { return true; }
        };

        ThermalControlEngine.ApplyResult rStock = ThermalControlEngine.applyProfile(fake, ThermalControlEngine.ThermalProfile.STOCK);
        assertTrue(rStock.success);
        assertTrue(cmds.get(cmds.size() - 1).contains("start mi_thermald"));
        assertTrue(cmds.get(cmds.size() - 1).contains("sconfig"));

        ThermalControlEngine.ApplyResult rDisable = ThermalControlEngine.applyProfile(fake, ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS);
        assertTrue(rDisable.success);
        String last = cmds.get(cmds.size() - 1);
        assertTrue(last.contains("stop mi_thermald"));
        assertTrue(last.contains("thermal_max_brightness"));
        assertTrue(last.contains("scaling_max_freq"));

        assertTrue(ThermalControlEngine.clearBrightnessThermalCap(fake));
        assertTrue(cmds.get(cmds.size() - 1).contains("echo 0 > /sys/class/thermal/thermal_message/thermal_max_brightness"));
    }
}
