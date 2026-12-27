package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNotNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class CpuParserTest {

    private static final String MT6897_POLICIES_SAMPLE =
            "===POLICY 0===\n"
            + "related_cpus=0 1 2 3\n"
            + "cpuinfo_min=480000\n"
            + "cpuinfo_max=2200000\n"
            + "scaling_cur=1300000\n"
            + "scaling_min=700000\n"
            + "scaling_max=1800000\n"
            + "governor=sugov_ext\n"
            + "avail_gov=sugov_ext conservative powersave performance schedutil\n"
            + "avail_freq=2200000 2000000 1800000 1600000 1300000 1000000 700000 480000\n"
            + "===POLICY 4===\n"
            + "related_cpus=4 5 6\n"
            + "cpuinfo_min=400000\n"
            + "cpuinfo_max=3200000\n"
            + "scaling_cur=2400000\n"
            + "scaling_min=400000\n"
            + "scaling_max=2800000\n"
            + "governor=sugov_ext\n"
            + "avail_gov=sugov_ext conservative powersave performance schedutil\n"
            + "avail_freq=3200000 3000000 2800000 2400000 2000000 1600000 1200000 400000\n"
            + "===POLICY 7===\n"
            + "related_cpus=7\n"
            + "cpuinfo_min=400000\n"
            + "cpuinfo_max=3350000\n"
            + "scaling_cur=600000\n"
            + "scaling_min=400000\n"
            + "scaling_max=2800000\n"
            + "governor=sugov_ext\n"
            + "avail_gov=sugov_ext conservative powersave performance schedutil\n"
            + "avail_freq=3350000 3100000 2800000 2400000 2000000 1600000 1200000 600000 400000\n";

    private CpuParserTest() {
    }

    public static void testParsesMt6897ClustersSeparatingCpuinfoAndScaling() {
        List<HardwareModels.CpuCluster> clusters = CpuParser.parsePolicies(MT6897_POLICIES_SAMPLE);
        assertEquals(3, clusters.size());

        HardwareModels.CpuCluster little = clusters.get(0);
        assertEquals(0, little.policyId);
        assertEquals("0 1 2 3", little.relatedCpus);
        assertEquals(480000L, little.cpuinfoMinKhz);
        assertEquals(2200000L, little.cpuinfoMaxKhz);
        assertEquals(700000L, little.scalingMinKhz);
        assertEquals(1800000L, little.scalingMaxKhz);
        assertEquals(1300000L, little.curFreqKhz);
        assertEquals("sugov_ext", little.governor);
        assertEquals(5, little.availableGovernors.size());
        // Frequencies must be sorted ascending
        assertEquals(480000L, little.availableFreqsKhz.get(0).longValue());
        assertEquals(2200000L, little.availableFreqsKhz.get(little.availableFreqsKhz.size() - 1).longValue());

        HardwareModels.CpuCluster big = clusters.get(2);
        assertEquals(7, big.policyId);
        assertEquals(3350000L, big.cpuinfoMaxKhz);
        assertEquals(2800000L, big.scalingMaxKhz);
    }

    public static void testComputesDynamicProfileTargetsFromCpuinfoMax() {
        List<HardwareModels.CpuCluster> clusters = CpuParser.parsePolicies(MT6897_POLICIES_SAMPLE);

        Map<Integer, HardwareModels.CpuTarget> eco = CpuParser.computeProfileTargets(clusters, CpuParser.PRESET_ECONOMY);
        assertEquals(3, eco.size());
        // Little ~75% of 2200MHz = 1650MHz -> snaps to 1600000
        assertEquals(1600000L, eco.get(0).maxKhz);
        // Medium ~62% of 3200MHz = 1984MHz -> snaps to 2000000
        assertEquals(2000000L, eco.get(4).maxKhz);
        // Big ~62% of 3350MHz = 2077MHz -> snaps to 2000000
        assertEquals(2000000L, eco.get(7).maxKhz);

        Map<Integer, HardwareModels.CpuTarget> bal = CpuParser.computeProfileTargets(clusters, CpuParser.PRESET_BALANCE);
        assertEquals(2200000L, bal.get(0).maxKhz);
        assertEquals(3200000L, bal.get(4).maxKhz);
        assertEquals(3350000L, bal.get(7).maxKhz);
        assertEquals("sugov_ext", bal.get(7).governor);

        Map<Integer, HardwareModels.CpuTarget> max = CpuParser.computeProfileTargets(clusters, CpuParser.PRESET_MAX);
        assertEquals(3350000L, max.get(7).maxKhz);
        assertTrue(max.get(7).minKhz >= 1200000L && max.get(7).minKhz <= 2000000L);
        assertEquals("performance", max.get(7).governor);
    }

    public static void testParsesProcStatLoadDeltaAndHandlesGarbage() {
        String prev = "cpu  1000 100 500 8000 200 100 100 0 0 0\ncpu0 250 25 125 2000 50 25 25 0 0 0";
        String curr = "cpu  1300 100 700 8400 200 100 200 0 0 0\ncpu0 350 25 175 2100 50 25 25 0 0 0";
        // total delta = 300+0+200+400+0+0+100 = 1000, idle delta = 400 -> 60% load
        assertEquals(60, CpuParser.parseCpuStatDelta(prev, curr));
        assertEquals(0, CpuParser.parseCpuStatDelta("", ""));
        assertEquals(0, CpuParser.parseCpuStatDelta("garbage", "also_garbage"));
        assertEquals(0, CpuParser.parseCpuStatDelta(curr, curr));
        assertTrue(CpuParser.parsePolicies("").isEmpty());
        assertTrue(CpuParser.parsePolicies("corrupted output\nno policies").isEmpty());
    }

    public static void testCpuRepositoryUsesChmodAndSafeOrdering() {
        List<String> executed = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                executed.add(command);
                if (command.contains("for p in /sys/devices/system/cpu/cpufreq/policy*")) {
                    return new ExecResult(0, MT6897_POLICIES_SAMPLE, "", false);
                }
                if (command.contains("cpu_watch.sh")) {
                    return new ExecResult(0, "27141", "", false);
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

        CpuRepository repo = new CpuRepository(fake);
        List<HardwareModels.CpuCluster> clusters = repo.readClusters();
        assertEquals(3, clusters.size());
        assertTrue(repo.isHyperCoolActive());

        executed.clear();
        assertTrue(repo.applyCluster(7, "schedutil", 1200000L, 3350000L));
        assertEquals(1, executed.size());
        String cmd = executed.get(0);
        assertTrue(cmd.contains("chmod u+w"));
        // Raising max (3350000 > old 2800000) writes max before min
        int maxWriteIdx = cmd.indexOf("echo 3350000 > ");
        int minWriteIdx = cmd.indexOf("echo 1200000 > ");
        assertTrue(maxWriteIdx > 0 && minWriteIdx > maxWriteIdx);

        // Lowering max below old min (600000 < old policy0 min 700000) writes min before max
        executed.clear();
        assertTrue(repo.applyCluster(0, "schedutil", 480000L, 600000L));
        String lowerCmd = executed.get(0);
        int lowerMinIdx = lowerCmd.indexOf("echo 480000 > ");
        int lowerMaxIdx = lowerCmd.indexOf("echo 600000 > ");
        assertTrue(lowerMinIdx > 0 && lowerMaxIdx > lowerMinIdx);

        // Reject invalid governor injection
        assertFalse(repo.applyCluster(7, "schedutil;reboot", 400000L, 3350000L));
        assertNotNull(repo.getStockSnapshot());
    }
}
