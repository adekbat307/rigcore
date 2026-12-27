package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

public final class ZramRepository {

    private static final String READ_ZRAM_CMD =
            "echo '===DISK==='; cat /sys/block/zram0/disksize 2>/dev/null; "
            + "echo '===ALGO==='; cat /sys/block/zram0/comp_algorithm 2>/dev/null; "
            + "echo '===STAT==='; cat /sys/block/zram0/mm_stat 2>/dev/null; "
            + "echo '===SWAP==='; cat /proc/sys/vm/swappiness 2>/dev/null; "
            + "echo '===MEM==='; head -n 5 /proc/meminfo 2>/dev/null";

    private static final String SETTINGS_CONF_CHECK =
            "[ -f /data/adb/zram_config/settings.conf ] && echo 1 || echo 0";

    private final ShellExecutor shell;

    public ZramRepository(ShellExecutor shell) {
        this.shell = shell;
    }

    public HardwareModels.ZramStatus readStatus() {
        if (!shell.isRootAvailable()) {
            return HardwareModels.ZramStatus.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_ZRAM_CMD, ShellExecutor.DEFAULT_TIMEOUT_MS);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return HardwareModels.ZramStatus.unavailable();
        }
        String out = res.stdout;
        String disk = GpuRepository.extractSection(out, "===DISK===", "===ALGO===");
        String algo = GpuRepository.extractSection(out, "===ALGO===", "===STAT===");
        String stat = GpuRepository.extractSection(out, "===STAT===", "===SWAP===");
        String swap = GpuRepository.extractSection(out, "===SWAP===", "===MEM===");
        String mem = GpuRepository.extractSection(out, "===MEM===", null);
        return ZramParser.parseZramStatus(disk, algo, stat, swap, mem);
    }

    public boolean setSwappiness(int value) {
        if (!shell.isRootAvailable()) {
            return false;
        }
        long clamped = CommandSanitizer.requireLongInRange(value, 0L, 200L);
        return shell.exec("echo " + clamped + " > /proc/sys/vm/swappiness", ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean hasExternalSettingsConf() {
        if (!shell.isRootAvailable()) {
            return false;
        }
        ShellExecutor.ExecResult res = shell.exec(SETTINGS_CONF_CHECK, 2000L);
        return res.isSuccess() && "1".equals(res.stdout.trim());
    }

    public HardwareModels.ZramApplyResult applyZramConfig(
            long sizeBytes,
            String algorithm,
            int swappiness,
            boolean syncSettingsConf) {
        if (!shell.isRootAvailable()) {
            return new HardwareModels.ZramApplyResult(false, "Требуется Root для изменения ZRAM");
        }
        if (algorithm != null && !algorithm.isEmpty() && !CommandSanitizer.isValidZramAlgo(algorithm)) {
            return new HardwareModels.ZramApplyResult(false, "Недопустимый алгоритм сжатия");
        }
        final long clampedSwap;
        final long safeBytes;
        try {
            clampedSwap = CommandSanitizer.requireLongInRange(swappiness, 0L, 200L);
            safeBytes = CommandSanitizer.requireLongInRange(sizeBytes, 0L, 24L * 1024L * 1024L * 1024L);
        } catch (IllegalArgumentException ex) {
            return new HardwareModels.ZramApplyResult(false, "Недопустимые параметры ZRAM: " + ex.getMessage());
        }

        HardwareModels.ZramStatus current = readStatus();
        HardwareModels.ZramSafetyResult safety = ZramParser.validateResizeSafety(current, safeBytes);
        if (!safety.allowed) {
            return new HardwareModels.ZramApplyResult(false, safety.reason);
        }

        StringBuilder cmd = new StringBuilder();
        if (current.diskSizeBytes > 0L) {
            cmd.append("swapoff /dev/block/zram0 && echo 1 > /sys/block/zram0/reset");
        } else {
            cmd.append("echo 1 > /sys/block/zram0/reset");
        }
        if (safeBytes == 0L) {
            cmd.append(" && echo 0 > /sys/block/zram0/disksize");
        } else {
            if (algorithm != null && !algorithm.isEmpty()) {
                cmd.append(" && echo ").append(algorithm).append(" > /sys/block/zram0/comp_algorithm");
            }
            cmd.append(" && echo ").append(safeBytes).append(" > /sys/block/zram0/disksize")
                    .append(" && mkswap /dev/block/zram0 >/dev/null")
                    .append(" && (swapon -p 100 /dev/block/zram0 2>/dev/null || swapon /dev/block/zram0)");
        }
        cmd.append(" && echo ").append(clampedSwap).append(" > /proc/sys/vm/swappiness");

        if (syncSettingsConf) {
            long sizeMb = safeBytes / (1024L * 1024L);
            String algoOut = (algorithm != null && !algorithm.isEmpty()) ? algorithm : current.activeAlgorithm;
            if (CommandSanitizer.isValidZramAlgo(algoOut)) {
                cmd.append("; if [ -d /data/adb/zram_config ]; then ");
                cmd.append("printf 'SIZE=%dM\\nALGO=%s\\nSWAP=%d\\n' ")
                        .append(sizeMb).append(' ').append(algoOut).append(' ').append(clampedSwap)
                        .append(" > /data/adb/zram_config/settings.conf; fi");
            }
        }

        ShellExecutor.ExecResult res = shell.exec(cmd.toString(), 15000L);
        if (!res.isSuccess()) {
            return new HardwareModels.ZramApplyResult(false, "Ошибка настройки ZRAM: " + res.stderr);
        }
        return new HardwareModels.ZramApplyResult(true, "ZRAM применён");
    }
}
