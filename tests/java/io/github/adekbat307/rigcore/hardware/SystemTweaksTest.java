package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.PresetCatalog;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class SystemTweaksTest {

    private SystemTweaksTest() {
    }

    public static void testParsesKernelTweaksStateCleanly() {
        String raw = ""
                + "tcp_avail=reno cubic bbr\n"
                + "tcp_cur=cubic\n"
                + "io_dev=/sys/block/sdc\n"
                + "io_sched=mq-deadline kyber bfq [cpq] none\n"
                + "io_ra=128\n"
                + "anim_win=0.5\n"
                + "fpsgo_exists=1\n"
                + "fpsgo_val=1\n";

        SystemTweaksEngine.TweaksState st = SystemTweaksEngine.parseState(raw);
        assertTrue(st.available);
        assertEquals("cubic", st.activeTcp);
        assertEquals(3, st.availableTcp.size());
        assertTrue(st.availableTcp.contains("bbr"));
        assertEquals("/sys/block/sdc", st.blockDevicePath);
        assertEquals("cpq", st.activeIoScheduler);
        assertEquals(5, st.availableIoSchedulers.size());
        assertTrue(st.availableIoSchedulers.contains("kyber"));
        assertEquals(128, st.readAheadKb);
        assertEquals(0.5, st.animScale, 0.05);
        assertTrue(st.hasFpsgo);
        assertTrue(st.fpsgoEnabled);
    }

    public static void testRejectsInjectionInSchedulerAndTcpNames() {
        List<String> cmds = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override public ExecResult exec(String command, long timeoutMs) {
                cmds.add(command);
                return new ExecResult(0, "ok", "", false);
            }
            @Override public boolean isRootAvailable() { return true; }
            @Override public boolean recheckRoot() { return true; }
        };

        assertFalse(SystemTweaksEngine.setIoScheduler(fake, "/sys/block/sdc", "kyber; rm -rf /"));
        assertFalse(SystemTweaksEngine.setTcpCongestion(fake, "cubic && id"));
        assertFalse(SystemTweaksEngine.setReadAheadKb(fake, "/sys/block/sdc", 99999));
        assertTrue(cmds.isEmpty());

        assertTrue(SystemTweaksEngine.setIoScheduler(fake, "/sys/block/sdc", "mq-deadline"));
        assertTrue(cmds.get(cmds.size() - 1).contains("echo 'mq-deadline' > /sys/block/sdc/queue/scheduler"));

        assertTrue(SystemTweaksEngine.setTcpCongestion(fake, "cubic"));
        assertTrue(cmds.get(cmds.size() - 1).contains("tcp_congestion_control"));

        assertTrue(SystemTweaksEngine.setAnimationScale(fake, 0.5f));
        assertTrue(cmds.get(cmds.size() - 1).contains("window_animation_scale 0.5"));

        SystemTweaksEngine.PresetApplyResult r = SystemTweaksEngine.applyPhonePreset(
                fake, PresetCatalog.phonePresetById("cool_gaming"), null);
        assertTrue(r.success);
        assertFalse(r.summary.isEmpty());
    }
}
