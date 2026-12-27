package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class GpuParserTest {

    private static final String MT6897_GPUFREQ_STATUS =
            "[GPUFREQ-DEBUG] Current Status of GPUFREQ\n"
            + "[GPU   OPP]      Index: 64, Freq:  265000, Volt:  48125, Vsram:  75000\n"
            + "[GPU   Segment]  SegmentID: 1, WorkingOPPNum: 65, SignedOPPNum: 69\n"
            + "[PPM Ceiling]    LimitIndex:  0, Limiter:  0, Priority:  9\n"
            + "[PPM Floor]      LimitIndex: 64, Limiter:  0, Priority:  9\n"
            + "[Power State]    PowerCount: 1, Active: 1, CG: 1, MTCMOS: 1, BUCK: 1\n";

    private static final String MT6897_OPP_TABLE =
            "[00] freq: 1400000, volt: 81875, vsram: 81875, posdiv: 1, margin: 11250, power: 3695\n"
            + "[01] freq: 1383000, volt: 81250, vsram: 81250, posdiv: 1, margin: 10625, power: 3597\n"
            + "[32] freq: 820000, volt: 65000, vsram: 75000, posdiv: 2, margin: 5000, power: 1500\n"
            + "[64] freq: 265000, volt: 48125, vsram: 75000, posdiv: 3, margin: 1875, power: 315\n";

    private GpuParserTest() {
    }

    public static void testParsesMt6897Gpufreqv2StatusAndOppTable() {
        HardwareModels.GpuStatus st = GpuParser.parseGpufreqStatus(MT6897_GPUFREQ_STATUS, "37", "0", "64", "-1");
        assertTrue(st.available);
        assertEquals(HardwareModels.GpuBackend.MTK_GPUFREQ_V2, st.backend);
        assertEquals(64, st.currentOppIndex);
        assertEquals(265, st.currentFreqMhz);
        assertEquals(481, st.voltageMv);
        assertEquals(37, st.utilizationPct);
        assertEquals(0, st.upboundOpp);
        assertEquals(64, st.boostOpp);
        assertEquals(-1, st.fixedOpp);

        List<HardwareModels.GpuOppEntry> table = GpuParser.parseOppTable(MT6897_OPP_TABLE);
        assertEquals(4, table.size());
        assertEquals(0, table.get(0).index);
        assertEquals(1400, table.get(0).freqMhz);
        assertEquals(818, table.get(0).voltageMv);
        assertEquals(64, table.get(3).index);
        assertEquals(265, table.get(3).freqMhz);
    }

    public static void testParsesDevfreqFallbackAndHandlesEmpty() {
        String devfreqRaw =
                "path=/sys/class/devfreq/13000000.mali\n"
                + "cur_freq=650000000\n"
                + "min_freq=265000000\n"
                + "max_freq=1400000000\n"
                + "governor=simple_ondemand\n"
                + "avail=265000000 650000000 1400000000\n";
        HardwareModels.GpuStatus df = GpuParser.parseDevfreq(devfreqRaw);
        assertTrue(df.available);
        assertEquals(HardwareModels.GpuBackend.DEVFREQ, df.backend);
        assertEquals(650, df.currentFreqMhz);
        assertEquals(265, df.minFreqMhz);
        assertEquals(1400, df.maxFreqMhz);
        assertEquals("simple_ondemand", df.governor);

        HardwareModels.GpuStatus empty = GpuParser.parseGpufreqStatus("", "", "", "", "");
        assertFalse(empty.available);
        assertEquals(0, empty.currentFreqMhz);
        assertTrue(GpuParser.parseOppTable("bad data").isEmpty());
    }

    public static void testGpuRepositoryDynamicBoundsFixedAndAutoReset() {
        List<String> commands = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                commands.add(command);
                if (command.contains("gpu_working_opp_table")) {
                    return new ExecResult(0, MT6897_OPP_TABLE, "", false);
                }
                if (command.contains("Mediatek_Mali_GPU_Governor")) {
                    return new ExecResult(0, "1", "", false);
                }
                return new ExecResult(0, "", "", false);
            }

            @Override
            public boolean isRootAvailable() {
                return true;
            }

            @Override
            public boolean recheckRoot() {
                return true;
            }
        };

        GpuRepository repo = new GpuRepository(fake);
        assertEquals(4, repo.readOppTable().size());
        assertTrue(repo.isMaliGovernorModuleActive());

        commands.clear();
        assertTrue(repo.setDynamicBounds(32, 64));
        String dyn = commands.get(0);
        assertTrue(dyn.contains("echo -1 > /proc/gpufreqv2/fix_target_opp_index"));
        assertTrue(dyn.contains("echo 32 > /sys/kernel/ged/hal/custom_upbound_gpu_freq"));
        assertTrue(dyn.contains("echo 64 > /sys/kernel/ged/hal/custom_boost_gpu_freq"));

        commands.clear();
        assertTrue(repo.setFixedOpp(0));
        assertTrue(commands.get(0).contains("echo 0 > /proc/gpufreqv2/fix_target_opp_index"));

        commands.clear();
        assertTrue(repo.resetAuto());
        String rst = commands.get(0);
        assertTrue(rst.contains("echo -1 > /proc/gpufreqv2/fix_target_opp_index"));
        assertTrue(rst.contains("echo 0 > /sys/kernel/ged/hal/custom_upbound_gpu_freq"));
        assertTrue(rst.contains("echo 64 > /sys/kernel/ged/hal/custom_boost_gpu_freq"));
    }
}
