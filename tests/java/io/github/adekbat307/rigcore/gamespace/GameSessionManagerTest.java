package io.github.adekbat307.rigcore.gamespace;

import io.github.adekbat307.rigcore.core.ShellExecutor;
import io.github.adekbat307.rigcore.hardware.HardwareModels;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertNotNull;
import static io.github.adekbat307.rigcore.TestRunner.assertNull;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class GameSessionManagerTest {

    private GameSessionManagerTest() {
    }

    public static void testHyperCoolBridgeParsesOnlyCpuAndRrWatchers() {
        String procScan =
                "6352|sh /data/adb/modules/hypercool/common/rr_watch.sh 120 60 1 1 0 adapt\n"
                + "20949|sh /data/adb/modules/hypercool/common/rr_watch.sh 120 60 1 1 0 adapt\n"
                + "27141|sh /data/adb/modules/hypercool/common/cpu_watch.sh\n"
                + "29875|sh /data/adb/modules/hypercool/common/bat_watch.sh 1 450\n"
                + "10300|io.github.adekbat307.rigcore\n";

        List<Integer> pids = HyperCoolBridge.parseWatcherPids(procScan);
        assertEquals(3, pids.size());
        assertTrue(pids.contains(6352));
        assertTrue(pids.contains(20949));
        assertTrue(pids.contains(27141));
        assertFalse(pids.contains(29875));
        assertFalse(pids.contains(10300));
    }

    public static void testHyperCoolCrashRecoveryVerifiesCmdlineBeforeSigcont() throws Exception {
        File tmp = File.createTempFile("rigcore_hc_pids", ".txt");
        tmp.deleteOnExit();
        Files.write(tmp.toPath(), "27141\n99999\n".getBytes(StandardCharsets.UTF_8));

        List<String> executed = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                executed.add(command);
                if (command.contains("/proc/27141/cmdline")) {
                    return new ExecResult(0, "sh /data/adb/modules/hypercool/common/cpu_watch.sh", "", false);
                }
                if (command.contains("/proc/99999/cmdline")) {
                    return new ExecResult(0, "com.android.chrome", "", false);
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

        HyperCoolBridge bridge = new HyperCoolBridge(fake, tmp);
        int resumed = bridge.recoverOrphanedPausedPids();
        assertEquals(1, resumed);
        assertFalse(tmp.exists());

        boolean sentCont27141 = false;
        boolean sentCont99999 = false;
        for (String c : executed) {
            if (c.contains("kill -CONT 27141")) sentCont27141 = true;
            if (c.contains("kill -CONT 99999")) sentCont99999 = true;
        }
        assertTrue(sentCont27141);
        assertFalse(sentCont99999);
    }

    public static void testHyperCoolRecoveryRetainsPidFileOnTransientTimeout() throws Exception {
        File tmp = File.createTempFile("rigcore_hc_timeout", ".txt");
        tmp.deleteOnExit();
        Files.write(tmp.toPath(), "27141\n".getBytes(StandardCharsets.UTF_8));

        ShellExecutor timeoutFake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                return new ExecResult(-1, "", "Command timed out", true);
            }
            @Override public boolean isRootAvailable() { return true; }
            @Override public boolean recheckRoot() { return true; }
        };
        HyperCoolBridge bridge = new HyperCoolBridge(timeoutFake, tmp);
        assertEquals(0, bridge.recoverOrphanedPausedPids());
        // PID file MUST be retained so next launch can still recover PID 27141
        assertTrue(tmp.exists());
    }

    public static void testGameSessionIgnoresSystemUiAndImeAndRestoresAfterGrace() {
        List<String> events = new ArrayList<>();
        GameModels.GameProfile pubg = new GameModels.GameProfile(
                "com.tencent.ig",
                "PUBG Mobile",
                GameModels.PerfPreset.MAX,
                GameModels.GpuMode.AUTO,
                0,
                120,
                true,
                true,
                true,
                true,
                true
        );

        final boolean[] manualHudBeforeGame = {false};
        GameSessionManager.Hooks hooks = new GameSessionManager.Hooks() {
            @Override
            public GameModels.GameProfile findProfile(String pkg) {
                return "com.tencent.ig".equals(pkg) ? pubg : null;
            }

            @Override
            public GameModels.NormalStateSnapshot captureNormalSnapshot() {
                events.add("captureSnapshot");
                return new GameModels.NormalStateSnapshot(manualHudBeforeGame[0], 60, false);
            }

            @Override
            public void pauseHyperCool() {
                events.add("pauseHyperCool");
            }

            @Override
            public void resumeHyperCool() {
                events.add("resumeHyperCool");
            }

            @Override
            public void applyGameProfile(GameModels.GameProfile profile) {
                events.add("apply:" + profile.perfPreset + ":" + profile.gpuMode);
            }

            @Override
            public void restoreNormalSnapshot(GameModels.NormalStateSnapshot snapshot) {
                events.add("restoreSnapshot");
            }

            @Override
            public void setHudActive(boolean active) {
                events.add("hud:" + active);
            }

            @Override
            public void setDrawerVisible(boolean visible, GameModels.GameProfile profile) {
                events.add("drawer:" + visible);
            }

            @Override
            public void setBypassCharging(boolean enabled) {
                events.add("bypass:" + enabled);
            }
        };

        GameSessionManager mgr = new GameSessionManager(hooks);
        mgr.onForegroundPackage("com.tencent.ig", 1000L);
        assertNotNull(mgr.getActiveGame());
        assertTrue(events.contains("captureSnapshot"));
        assertTrue(events.contains("pauseHyperCool"));
        assertTrue(events.contains("apply:MAX:AUTO"));
        assertTrue(events.contains("hud:true"));
        assertTrue(events.contains("drawer:true"));

        // SystemUI / keyboard / self overlay must NOT trigger exit
        mgr.onForegroundPackage("com.android.systemui", 1200L);
        mgr.onForegroundPackage("com.google.android.inputmethod.latin", 1300L);
        mgr.onForegroundPackage("io.github.adekbat307.rigcore", 1400L);
        mgr.onTick(5000L, new HardwareModels.BatteryThermalStatus(60, true, 39.0f, 15.0f, 3500, 4.1f, 60f, 50f));
        assertNotNull(mgr.getActiveGame());
        assertTrue(events.contains("bypass:true"));

        // Exit to launcher starts 1500ms grace timer
        mgr.onForegroundPackage("com.miui.home", 6000L);
        mgr.onTick(7000L, new HardwareModels.BatteryThermalStatus(60, true, 39.0f, 0f, 0, 4.1f, 60f, 50f));
        assertNotNull(mgr.getActiveGame());

        // Returning before grace expires cancels exit
        mgr.onForegroundPackage("com.tencent.ig", 7200L);
        mgr.onTick(9000L, new HardwareModels.BatteryThermalStatus(60, true, 39.0f, 0f, 0, 4.1f, 60f, 50f));
        assertNotNull(mgr.getActiveGame());

        // Real exit after 1500ms grace restores everything including bypass:false and hud:false
        mgr.onForegroundPackage("com.miui.home", 10000L);
        mgr.onTick(11600L, new HardwareModels.BatteryThermalStatus(60, true, 39.0f, 0f, 0, 4.1f, 60f, 50f));
        assertNull(mgr.getActiveGame());
        assertTrue(events.contains("restoreSnapshot"));
        assertTrue(events.contains("resumeHyperCool"));
        assertTrue(events.contains("bypass:false"));
        assertTrue(events.contains("hud:false"));
        assertTrue(events.contains("drawer:false"));
    }

    public static void testBypassChargingBatteryThresholds() {
        // Below 20% never engages
        assertEquals(GameModels.BypassAction.KEEP,
                GameSessionManager.evaluateBypassCharging(true, true, 19, false));
        // >= 20% while charging engages
        assertEquals(GameModels.BypassAction.ENABLE,
                GameSessionManager.evaluateBypassCharging(true, true, 20, false));
        // Currently bypassed at 16% stays enabled (hysteresis)
        assertEquals(GameModels.BypassAction.KEEP,
                GameSessionManager.evaluateBypassCharging(true, true, 16, true));
        // Drops below 15% forces disable
        assertEquals(GameModels.BypassAction.DISABLE,
                GameSessionManager.evaluateBypassCharging(true, true, 14, true));
        // Unplugged forces disable
        assertEquals(GameModels.BypassAction.DISABLE,
                GameSessionManager.evaluateBypassCharging(true, false, 80, true));

        // Regression test: when input_suspend=1 flips battery/status to "Not charging" while pluggedIn=true,
        // bypass MUST NOT oscillate to DISABLE!
        List<String> bypassEvents = new ArrayList<>();
        GameModels.GameProfile gameNoAutoBypass = new GameModels.GameProfile(
                "com.game.test", "Test", GameModels.PerfPreset.STOCK, GameModels.GpuMode.AUTO,
                -1, 0, false, false, false, false, false
        );
        GameSessionManager mgr = new GameSessionManager(new GameSessionManager.Hooks() {
            @Override public GameModels.GameProfile findProfile(String pkg) { return "com.game.test".equals(pkg) ? gameNoAutoBypass : null; }
            @Override public GameModels.NormalStateSnapshot captureNormalSnapshot() { return new GameModels.NormalStateSnapshot(false, 0, false); }
            @Override public void pauseHyperCool() {}
            @Override public void resumeHyperCool() {}
            @Override public void applyGameProfile(GameModels.GameProfile profile) {}
            @Override public void restoreNormalSnapshot(GameModels.NormalStateSnapshot snapshot) {}
            @Override public void setHudActive(boolean active) {}
            @Override public void setDrawerVisible(boolean visible, GameModels.GameProfile profile) {}
            @Override public void setBypassCharging(boolean enabled) { bypassEvents.add("bypass:" + enabled); }
        });
        mgr.onForegroundPackage("com.game.test", 1000L);
        HardwareModels.BatteryThermalStatus pluggedNotCharging = new HardwareModels.BatteryThermalStatus(
                60, false, true, 39.0f, 0f, 0, 4.1f, 55f, 45f
        );
        assertTrue(mgr.toggleManualBypassCharging(pluggedNotCharging));
        assertEquals(1, bypassEvents.size());
        assertEquals("bypass:true", bypassEvents.get(0));
        // Next tick with charging=false, pluggedIn=true MUST stay enabled (no oscillation!)
        mgr.onTick(2000L, pluggedNotCharging);
        assertEquals(1, bypassEvents.size());
        // Exiting/destroying MUST reset bypass:false even though profile.bypassCharging was false!
        mgr.forceExitAll();
        assertTrue(bypassEvents.contains("bypass:false"));
    }

    public static void testGameProfileStoreJsonRoundTrip() throws Exception {
        GameModels.GameProfile p1 = new GameModels.GameProfile(
                "com.miHoYo.GenshinImpact",
                "Genshin\t\"Impact\"",
                GameModels.PerfPreset.CUSTOM,
                GameModels.GpuMode.CEILING_OPP,
                18,
                90,
                true,
                true,
                false,
                true,
                true
        );
        GameModels.GameProfile p2 = new GameModels.GameProfile(
                "com.tencent.tmgp.sgame",
                "Honor of Kings",
                GameModels.PerfPreset.BALANCE,
                GameModels.GpuMode.AUTO,
                -1,
                120,
                false,
                false,
                true,
                false,
                false
        );

        String json = GameProfileStore.serialize(Arrays.asList(p1, p2));
        assertFalse(json.contains("\t"));
        List<GameModels.GameProfile> restored = GameProfileStore.deserialize(json);
        assertEquals(2, restored.size());
        assertEquals("com.miHoYo.GenshinImpact", restored.get(0).packageName);
        assertEquals("Genshin\t\"Impact\"", restored.get(0).label);
        assertEquals(GameModels.PerfPreset.CUSTOM, restored.get(0).perfPreset);
        assertEquals(GameModels.GpuMode.CEILING_OPP, restored.get(0).gpuMode);
        assertEquals(18, restored.get(0).customGpuOpp);
        assertEquals(90, restored.get(0).refreshRateHz);
        assertTrue(restored.get(0).pauseHyperCool);
        assertTrue(restored.get(0).bypassCharging);

        assertEquals("com.tencent.tmgp.sgame", restored.get(1).packageName);
        assertFalse(restored.get(1).pauseHyperCool);
        assertTrue(GameProfileStore.deserialize("broken json").isEmpty());
        assertEquals("[]", GameProfileStore.serialize(Collections.emptyList()));

        File dir = Files.createTempDirectory("rigcore_gp_store").toFile();
        File storeFile = new File(dir, "profiles.json");
        GameProfileStore store = new GameProfileStore(storeFile);
        store.save(p1);
        assertEquals(1, store.loadAll().size());
        assertEquals("Genshin\t\"Impact\"", store.loadAll().get(0).label);
        assertFalse(new File(dir, "profiles.json.tmp").exists());
        storeFile.delete();
        dir.delete();
    }
}
