package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class StorageMemoryTouchTest {

    private StorageMemoryTouchTest() {
    }

    public static void testParsesLiveTouchUfsF2fsAndRamState() {
        String raw = ""
                + "touch_uclamp_exists=1\n"
                + "touch_uclamp_min=40.00\n"
                + "touch_uclamp_lat=1\n"
                + "disp_uclamp_exists=1\n"
                + "disp_uclamp_min=25.00\n"
                + "disp_uclamp_lat=1\n"
                + "touch_dev_exists=1\n"
                + "touch_doze=0\n"
                + "touch_smooth=0\n"
                + "touch_boost_svc=running\n"
                + "mi_speed_touch=true\n"
                + "long_press_ms=250\n"
                + "ufs_dir=/sys/devices/platform/soc/112b0000.ufshci\n"
                + "ufs_clkscale=1\n"
                + "ufs_clkgate=1\n"
                + "ufs_ah8=2000\n"
                + "ufs_wb_on=1\n"
                + "ufs_wb_flush=0\n"
                + "ufs_wb_avail=0x0000000A\n"
                + "ufs_health_a=0x01\n"
                + "ufs_cur_hz=273000000\n"
                + "ufs_max_hz=458333313\n"
                + "f2fs_dir=/sys/fs/f2fs/dm-66\n"
                + "f2fs_gc_urgent=0\n"
                + "f2fs_discard_gran=16\n"
                + "f2fs_cp_int=30\n"
                + "blk_dev=/sys/block/sdc\n"
                + "blk_rq_aff=1\n"
                + "blk_nr_req=63\n"
                + "lru_ttl_exists=1\n"
                + "lru_min_ttl=1000\n"
                + "vm_wm_scale=100\n"
                + "vm_min_free=32768\n"
                + "vm_dirty_wb=1500\n"
                + "am_max_cached=64\n";

        StorageMemoryTouchEngine.TuningState st = StorageMemoryTouchEngine.parseState(raw);
        assertTrue(st.available);
        assertTrue(st.hasTouchUclamp);
        assertEquals(40, st.touchUclampMinPct);
        assertTrue(st.touchLatencySensitive);
        assertTrue(st.hasDisplayUclamp);
        assertEquals(25, st.displayUclampMinPct);
        assertTrue(st.displayLatencySensitive);
        assertTrue(st.hasTouchDev);
        assertFalse(st.touchDozeAnalysis);
        assertTrue(st.touchBoostDaemonRunning);
        assertTrue(st.miSpeedTouch);
        assertEquals(250, st.longPressTimeoutMs);

        assertEquals("/sys/devices/platform/soc/112b0000.ufshci", st.ufsDir);
        assertTrue(st.ufsClkScale);
        assertTrue(st.ufsClkGate);
        assertEquals(2000, st.ufsAutoHibern8Us);
        assertTrue(st.ufsWbOn);
        assertFalse(st.ufsWbFlushEn);
        assertEquals(100, st.ufsWbAvailPct);
        assertEquals(1, st.ufsLifeTimeEstA);
        assertEquals(273, st.ufsCurMhz);
        assertEquals(458, st.ufsMaxMhz);

        assertEquals("/sys/fs/f2fs/dm-66", st.f2fsDir);
        assertEquals(0, st.f2fsGcUrgent);
        assertEquals(16, st.f2fsDiscardGranularity);
        assertEquals(30, st.f2fsCpIntervalSec);

        assertEquals("/sys/block/sdc", st.blockDevPath);
        assertEquals(1, st.blockRqAffinity);
        assertEquals(63, st.blockNrRequests);

        assertTrue(st.hasLruMinTtl);
        assertEquals(1000, st.lruMinTtlMs);
        assertEquals(100, st.watermarkScaleFactor);
        assertEquals(32768, st.minFreeKbytes);
        assertEquals(1500, st.dirtyWritebackCs);
        assertEquals(64, st.maxCachedProcesses);
    }

    public static void testRejectsInvalidAndInjectedTouchUfsF2fsRamArguments() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new FakeShell(cmds, true);

        assertFalse(StorageMemoryTouchEngine.setTouchUclampMin(fake, -5));
        assertFalse(StorageMemoryTouchEngine.setTouchUclampMin(fake, 105));
        assertFalse(StorageMemoryTouchEngine.setDisplayUclampMin(fake, 101));
        assertFalse(StorageMemoryTouchEngine.setLongPressTimeoutMs(fake, 50));
        assertFalse(StorageMemoryTouchEngine.setLongPressTimeoutMs(fake, 3000));
        assertFalse(StorageMemoryTouchEngine.setUfsClkScale(fake, "/etc/passwd", false));
        assertFalse(StorageMemoryTouchEngine.setUfsAutoHibern8(fake, "/sys/devices/platform/soc/112b0000.ufshci", -1));
        assertFalse(StorageMemoryTouchEngine.setUfsAutoHibern8(fake, "/sys/devices/platform/soc/112b0000.ufshci", 999999));
        assertFalse(StorageMemoryTouchEngine.setF2fsGcUrgent(fake, "/tmp/bad", 1));
        assertFalse(StorageMemoryTouchEngine.setF2fsGcUrgent(fake, "/sys/fs/f2fs/dm-66", 9));
        assertFalse(StorageMemoryTouchEngine.setF2fsDiscardGranularity(fake, "/sys/fs/f2fs/dm-66", 0));
        assertFalse(StorageMemoryTouchEngine.setBlockRqAffinity(fake, "/sys/block/sdc", 5));
        assertFalse(StorageMemoryTouchEngine.setBlockNrRequests(fake, "/sys/block/sdc", 4));
        assertFalse(StorageMemoryTouchEngine.setLruMinTtlMs(fake, -10));
        assertFalse(StorageMemoryTouchEngine.setWatermarkScaleFactor(fake, 2));
        assertFalse(StorageMemoryTouchEngine.setMinFreeKbytes(fake, 500));
        assertFalse(StorageMemoryTouchEngine.setMaxCachedProcesses(fake, -1));
        assertTrue(cmds.isEmpty(), "Rejected arguments must not issue shell commands");
    }

    public static void testIssuesSafeRootCommandsForTouchUfsF2fsAndRam() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new FakeShell(cmds, true);
        String ufs = "/sys/devices/platform/soc/112b0000.ufshci";
        String f2fs = "/sys/fs/f2fs/dm-66";
        String blk = "/sys/block/sdc";

        assertTrue(StorageMemoryTouchEngine.setTouchUclampMin(fake, 40));
        assertTrue(cmds.get(cmds.size() - 1).contains("/dev/cpuctl/touch/cpu.uclamp.min"));

        assertTrue(StorageMemoryTouchEngine.setDisplayUclampMin(fake, 25));
        assertTrue(cmds.get(cmds.size() - 1).contains("/dev/cpuctl/display/cpu.uclamp.min"));

        assertTrue(StorageMemoryTouchEngine.setMiSpeedTouch(fake, true));
        assertTrue(cmds.get(cmds.size() - 1).contains("cloud_turbo_sched_enable_speed_touch true"));

        assertTrue(StorageMemoryTouchEngine.setLongPressTimeoutMs(fake, 250));
        assertTrue(cmds.get(cmds.size() - 1).contains("long_press_timeout 250"));

        assertTrue(StorageMemoryTouchEngine.applyTouchTurboPreset(fake, true).success);
        String touchPreset = cmds.get(cmds.size() - 1);
        assertTrue(touchPreset.contains("/dev/cpuctl/touch/cpu.uclamp.min"));
        assertTrue(touchPreset.contains("/dev/cpuctl/display/cpu.uclamp.min"));
        assertTrue(touchPreset.contains("boost_ta"));

        assertTrue(StorageMemoryTouchEngine.setUfsClkScale(fake, ufs, false));
        assertTrue(cmds.get(cmds.size() - 1).contains(ufs + "/clkscale_enable"));

        assertTrue(StorageMemoryTouchEngine.setUfsAutoHibern8(fake, ufs, 0));
        assertTrue(cmds.get(cmds.size() - 1).contains(ufs + "/auto_hibern8"));

        assertTrue(StorageMemoryTouchEngine.setUfsWriteBooster(fake, ufs, true));
        assertTrue(cmds.get(cmds.size() - 1).contains(ufs + "/wb_on"));

        assertTrue(StorageMemoryTouchEngine.setF2fsGcUrgent(fake, f2fs, 1));
        assertTrue(cmds.get(cmds.size() - 1).contains(f2fs + "/gc_urgent"));

        assertTrue(StorageMemoryTouchEngine.setBlockRqAffinity(fake, blk, 2));
        assertTrue(cmds.get(cmds.size() - 1).contains(blk + "/queue/rq_affinity"));

        assertTrue(StorageMemoryTouchEngine.applyUfsTurboPreset(fake, ufs, f2fs, blk, true).success);
        String ufsPreset = cmds.get(cmds.size() - 1);
        assertTrue(ufsPreset.contains("clkscale_enable"));
        assertTrue(ufsPreset.contains("rq_affinity"));

        assertTrue(StorageMemoryTouchEngine.compactMemory(fake).success);
        assertTrue(cmds.get(cmds.size() - 1).contains("/proc/sys/vm/compact_memory"));

        assertTrue(StorageMemoryTouchEngine.setLruMinTtlMs(fake, 2000));
        assertTrue(cmds.get(cmds.size() - 1).contains("/sys/kernel/mm/lru_gen/min_ttl_ms"));

        assertTrue(StorageMemoryTouchEngine.setMaxCachedProcesses(fake, 64));
        assertTrue(cmds.get(cmds.size() - 1).contains("device_config put activity_manager max_cached_processes 64"));

        assertTrue(StorageMemoryTouchEngine.setMaxCachedProcesses(fake, 0));
        assertTrue(cmds.get(cmds.size() - 1).contains("device_config delete activity_manager max_cached_processes"));

        assertTrue(StorageMemoryTouchEngine.applyRamProfile(fake, "GAMING").success);
        String ramPreset = cmds.get(cmds.size() - 1);
        assertTrue(ramPreset.contains("lru_gen/enabled"));
        assertTrue(ramPreset.contains("watermark_scale_factor"));
        assertTrue(ramPreset.contains("compact_memory"));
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
