package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ExperimentalTweaksTest {

    private ExperimentalTweaksTest() {
    }

    public static void testParsesLiveExperimentalKernelState() {
        String raw = ""
                + "lru_gen_exists=1\n"
                + "lru_gen=0x0007\n"
                + "thp_exists=1\n"
                + "thp=always [madvise] never\n"
                + "uclamp_exists=1\n"
                + "uclamp_min=20.00\n"
                + "uclamp_lat=1\n"
                + "eas_exists=1\n"
                + "eas=1\n"
                + "vm_vfs=80\n"
                + "vm_cluster=0\n"
                + "vm_dirty=40\n"
                + "vm_dirty_bg=20\n"
                + "ged_boost_exists=1\n"
                + "ged_boost=50\n"
                + "ged_fbo_exists=1\n"
                + "ged_fbo=1\n"
                + "fpsgo_ta_exists=1\n"
                + "fpsgo_ta=1\n"
                + "fpsgo_vip_exists=1\n"
                + "fpsgo_vip=0\n"
                + "fpsgo_ceil_exists=1\n"
                + "fpsgo_ceil=1\n"
                + "dvfsrc_exists=1\n"
                + "dvfsrc_avail=800000000 3094000000 5500000000 8533000000\n"
                + "dvfsrc_min=3094000000\n"
                + "dvfsrc_cur=5500000000\n"
                + "tcp_tfo=3\n"
                + "tcp_ecn=2\n"
                + "tcp_lowlat=1\n"
                + "blk_dev=/sys/block/sdc\n"
                + "blk_iostats=0\n"
                + "blk_nomerges=2\n";

        ExperimentalTweaksEngine.ExperimentalState st = ExperimentalTweaksEngine.parseState(raw);
        assertTrue(st.available);
        assertTrue(st.hasMglru);
        assertTrue(st.mglruEnabled);
        assertTrue(st.hasThp);
        assertEquals("madvise", st.thpMode);
        assertTrue(st.hasTopAppUclamp);
        assertEquals(20, st.topAppUclampMinPct);
        assertTrue(st.topAppLatencySensitive);
        assertTrue(st.hasEas);
        assertTrue(st.easEnabled);
        assertEquals(80, st.vfsCachePressure);
        assertEquals(0, st.pageCluster);
        assertEquals(40, st.dirtyRatio);
        assertEquals(20, st.dirtyBackgroundRatio);
        assertTrue(st.hasGedBoost);
        assertEquals(50, st.gedGpuBoostLevel);
        assertTrue(st.hasGedFrameBaseOpt);
        assertTrue(st.gedFrameBaseOpt);
        assertTrue(st.hasFpsgoBoostTa);
        assertTrue(st.fpsgoBoostTa);
        assertTrue(st.hasFpsgoBoostVip);
        assertFalse(st.fpsgoBoostVip);
        assertTrue(st.hasFpsgoCeiling);
        assertTrue(st.fpsgoCeiling);
        assertTrue(st.hasDvfsrc);
        assertEquals(4, st.dvfsrcAvailFreqsHz.size());
        assertEquals(3094000000L, st.dvfsrcMinFreqHz);
        assertEquals(5500000000L, st.dvfsrcCurFreqHz);
        assertEquals(3, st.tcpFastOpen);
        assertEquals(2, st.tcpEcn);
        assertTrue(st.tcpLowLatency);
        assertEquals("/sys/block/sdc", st.blockDevPath);
        assertFalse(st.blockIoStats);
        assertEquals(2, st.blockNoMerges);
    }

    public static void testRejectsInvalidAndInjectedExperimentalArguments() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new FakeShell(cmds, true);

        assertFalse(ExperimentalTweaksEngine.setThpMode(fake, "always; id"));
        assertFalse(ExperimentalTweaksEngine.setTopAppUclampMin(fake, -1));
        assertFalse(ExperimentalTweaksEngine.setTopAppUclampMin(fake, 101));
        assertFalse(ExperimentalTweaksEngine.setVmPageCluster(fake, 9));
        assertFalse(ExperimentalTweaksEngine.setVfsCachePressure(fake, 5));
        assertFalse(ExperimentalTweaksEngine.setDirtyRatios(fake, 10, 25)); // bg > dirty
        assertFalse(ExperimentalTweaksEngine.setGedGpuBoostLevel(fake, 150));
        assertFalse(ExperimentalTweaksEngine.setDvfsrcMinFreq(fake, 0L));
        assertFalse(ExperimentalTweaksEngine.setTcpFastOpen(fake, 99));
        assertFalse(ExperimentalTweaksEngine.setTcpEcn(fake, 5));
        assertFalse(ExperimentalTweaksEngine.setBlockIoStats(fake, "/etc/passwd", false));
        assertFalse(ExperimentalTweaksEngine.setBlockNoMerges(fake, "/sys/block/sdc", 9));
        assertTrue(cmds.isEmpty(), "Rejected inputs must never execute shell commands");
    }

    public static void testAppliesValidExperimentalCommandsAndResetAll() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new FakeShell(cmds, true);

        assertTrue(ExperimentalTweaksEngine.setMglruEnabled(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("/sys/kernel/mm/lru_gen/enabled"));

        assertTrue(ExperimentalTweaksEngine.setThpMode(fake, "madvise"));
        assertTrue(cmds.get(cmds.size() - 1).contains("echo 'madvise' > /sys/kernel/mm/transparent_hugepage/enabled"));

        assertTrue(ExperimentalTweaksEngine.setTopAppUclampMin(fake, 30));
        assertTrue(cmds.get(cmds.size() - 1).contains("/dev/cpuctl/top-app/cpu.uclamp.min"));

        assertTrue(ExperimentalTweaksEngine.setTopAppLatencySensitive(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("cpu.uclamp.latency_sensitive"));

        assertTrue(ExperimentalTweaksEngine.setEnergyAwareScheduling(fake, false));
        assertTrue(cmds.get(cmds.size() - 1).contains("/proc/sys/kernel/sched_energy_aware"));

        assertTrue(ExperimentalTweaksEngine.setDirtyRatios(fake, 15, 5));
        assertTrue(cmds.get(cmds.size() - 1).contains("dirty_ratio"));
        assertTrue(cmds.get(cmds.size() - 1).contains("dirty_background_ratio"));

        assertTrue(ExperimentalTweaksEngine.setGedGpuBoostLevel(fake, 100));
        assertTrue(cmds.get(cmds.size() - 1).contains("/sys/kernel/ged/hal/gpu_boost_level"));

        assertTrue(ExperimentalTweaksEngine.setFpsgoBoostTa(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("/sys/kernel/fpsgo/fbt/boost_ta"));

        assertTrue(ExperimentalTweaksEngine.setDvfsrcMinFreq(fake, 5500000000L));
        assertTrue(cmds.get(cmds.size() - 1).contains("/sys/class/devfreq/mtk-dvfsrc-devfreq/min_freq"));

        assertTrue(ExperimentalTweaksEngine.setThermalHalOverride(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("cmd thermalservice override-status 0"));

        assertTrue(ExperimentalTweaksEngine.setThermalHalOverride(fake, false));
        assertTrue(cmds.get(cmds.size() - 1).contains("cmd thermalservice reset"));

        assertTrue(ExperimentalTweaksEngine.setFixedPerformanceMode(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("set-fixed-performance-mode-enabled true"));

        assertTrue(ExperimentalTweaksEngine.setDisableHwOverlays(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("service call SurfaceFlinger 1008 i32 1"));

        ExperimentalTweaksEngine.ActionResult trim = ExperimentalTweaksEngine.runFstrim(fake);
        assertTrue(trim.success);
        assertTrue(cmds.get(cmds.size() - 1).contains("sm fstrim"));

        ExperimentalTweaksEngine.ActionResult reset = ExperimentalTweaksEngine.resetAllToStock(fake, "/sys/block/sdc", 800000000L);
        assertTrue(reset.success);
        String resetCmd = cmds.get(cmds.size() - 1);
        assertTrue(resetCmd.contains("sched_energy_aware"));
        assertTrue(resetCmd.contains("cmd thermalservice reset"));
        assertTrue(resetCmd.contains("set-fixed-performance-mode-enabled false"));
        assertTrue(resetCmd.contains("SurfaceFlinger 1008 i32 0"));
    }

    private static final class FakeShell implements ShellExecutor {
        private final List<String> cmds;
        private final boolean root;

        FakeShell(List<String> cmds, boolean root) {
            this.cmds = cmds;
            this.root = root;
        }

        @Override
        public ExecResult exec(String command, long timeoutMs) {
            cmds.add(command);
            return new ExecResult(0, "ok", "", false);
        }

        @Override
        public boolean isRootAvailable() {
            return root;
        }

        @Override
        public boolean recheckRoot() {
            return root;
        }
    }
}
