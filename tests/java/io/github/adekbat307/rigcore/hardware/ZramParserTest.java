package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

import static io.github.adekbat307.rigcore.TestRunner.assertEquals;
import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class ZramParserTest {

    private static final String MT6897_MM_STAT =
            "5114073088 1838451654 1923866624        0 2542297088    75245   642565    69922   324009   793323";

    private static final String MEMINFO_LOW =
            "MemTotal:       11744051 kB\n"
            + "MemFree:          450000 kB\n"
            + "MemAvailable:    3072000 kB\n";

    private static final String MEMINFO_HIGH =
            "MemTotal:       11744051 kB\n"
            + "MemFree:         2450000 kB\n"
            + "MemAvailable:    6144000 kB\n";

    private ZramParserTest() {
    }

    public static void testParsesMt6897ZramMmStatAndRatio() {
        HardwareModels.ZramStatus st = ZramParser.parseZramStatus(
                "12884901888",
                "lzo lzo-rle [lz4] zstd",
                MT6897_MM_STAT,
                "150",
                MEMINFO_LOW
        );
        assertTrue(st.available);
        assertEquals(12288L, st.diskSizeMb);
        assertEquals("lz4", st.activeAlgorithm);
        assertEquals(4, st.availableAlgorithms.size());
        assertEquals(150, st.swappiness);
        assertEquals(4877L, st.origDataMb);
        assertEquals(1753L, st.comprDataMb);
        assertTrue(st.compressionRatio > 2.75 && st.compressionRatio < 2.82);
        assertEquals(3000L, st.memAvailableMb);
    }

    public static void testHandlesZeroCompressedWithoutNaNOrInfinity() {
        HardwareModels.ZramStatus st = ZramParser.parseZramStatus(
                "0",
                "[lz4] zstd",
                "0 0 0 0 0 0 0 0",
                "60",
                MEMINFO_HIGH
        );
        assertEquals(0.0, st.compressionRatio);
        assertFalse(Double.isNaN(st.compressionRatio));
        assertFalse(Double.isInfinite(st.compressionRatio));

        HardwareModels.ZramStatus broken = ZramParser.parseZramStatus("", "", "corrupt", "", "");
        assertFalse(broken.available);
        assertEquals(0.0, broken.compressionRatio);
    }

    public static void testOomSafetyGuardBlocksUnsafeSwapoff() {
        HardwareModels.ZramStatus tight = ZramParser.parseZramStatus(
                "12884901888", "[lz4] zstd", MT6897_MM_STAT, "150", MEMINFO_LOW
        );
        // orig=4877 MB + 512 MB safety = 5389 MB required, MemAvailable=3000 MB -> blocked (~2389 MB short)
        HardwareModels.ZramSafetyResult blocked = ZramParser.validateResizeSafety(tight, 8L * 1024L * 1024L * 1024L);
        assertFalse(blocked.allowed);
        assertTrue(blocked.missingMb >= 2380L && blocked.missingMb <= 2400L);

        HardwareModels.ZramStatus ample = ZramParser.parseZramStatus(
                "12884901888", "[lz4] zstd", MT6897_MM_STAT, "150", MEMINFO_HIGH
        );
        // MemAvailable=6000 MB > 5389 MB -> allowed
        HardwareModels.ZramSafetyResult ok = ZramParser.validateResizeSafety(ample, 8L * 1024L * 1024L * 1024L);
        assertTrue(ok.allowed);
        assertEquals(0L, ok.missingMb);
    }

    public static void testZramRepositoryRefusesSwapoffOnOomButAllowsSwappiness() {
        List<String> executed = new ArrayList<>();
        ShellExecutor fake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                executed.add(command);
                if (command.contains("/sys/block/zram0/disksize") && command.contains("/proc/meminfo")) {
                    String batch = "===DISK===\n12884901888\n===ALGO===\nlzo lzo-rle [lz4] zstd\n"
                            + "===STAT===\n" + MT6897_MM_STAT + "\n===SWAP===\n150\n===MEM===\n" + MEMINFO_LOW;
                    return new ExecResult(0, batch, "", false);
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

        ZramRepository repo = new ZramRepository(fake);
        HardwareModels.ZramApplyResult res = repo.applyZramConfig(4L * 1024L * 1024L * 1024L, "zstd", 120, false);
        assertFalse(res.success);
        for (String cmd : executed) {
            assertFalse(cmd.contains("swapoff"));
        }

        executed.clear();
        assertTrue(repo.setSwappiness(100));
        assertEquals(1, executed.size());
        assertTrue(executed.get(0).contains("echo 100 > /proc/sys/vm/swappiness"));

        // Out-of-range swappiness returns error result instead of throwing
        HardwareModels.ZramApplyResult bad = repo.applyZramConfig(4L * 1024L * 1024L * 1024L, "lz4", 999, false);
        assertFalse(bad.success);

        // Safe apply must chain swapoff with && (not ;) so failure aborts reset
        List<String> okExec = new ArrayList<>();
        ShellExecutor ampleFake = new ShellExecutor() {
            @Override
            public ExecResult exec(String command, long timeoutMs) {
                okExec.add(command);
                if (command.contains("/proc/meminfo")) {
                    String batch = "===DISK===\n12884901888\n===ALGO===\n[lz4] zstd\n"
                            + "===STAT===\n" + MT6897_MM_STAT + "\n===SWAP===\n150\n===MEM===\n" + MEMINFO_HIGH;
                    return new ExecResult(0, batch, "", false);
                }
                return new ExecResult(0, "", "", false);
            }
            @Override public boolean isRootAvailable() { return true; }
            @Override public boolean recheckRoot() { return true; }
        };
        ZramRepository ampleRepo = new ZramRepository(ampleFake);
        HardwareModels.ZramApplyResult applied = ampleRepo.applyZramConfig(8L * 1024L * 1024L * 1024L, "zstd", 100, false);
        assertTrue(applied.success);
        String applyCmd = okExec.get(okExec.size() - 1);
        assertTrue(applyCmd.contains("swapoff /dev/block/zram0 && echo 1 > /sys/block/zram0/reset"));
    }
}
