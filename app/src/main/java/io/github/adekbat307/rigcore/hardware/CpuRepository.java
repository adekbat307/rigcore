package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CpuRepository {

    private static final String READ_POLICIES_CMD =
            "for p in /sys/devices/system/cpu/cpufreq/policy*; do "
            + "[ -d \"$p\" ] || continue; "
            + "id=${p##*policy}; "
            + "echo \"===POLICY $id===\"; "
            + "echo \"related_cpus=$(cat \"$p/related_cpus\" 2>/dev/null)\"; "
            + "echo \"cpuinfo_min=$(cat \"$p/cpuinfo_min_freq\" 2>/dev/null)\"; "
            + "echo \"cpuinfo_max=$(cat \"$p/cpuinfo_max_freq\" 2>/dev/null)\"; "
            + "echo \"scaling_cur=$(cat \"$p/scaling_cur_freq\" 2>/dev/null)\"; "
            + "echo \"scaling_min=$(cat \"$p/scaling_min_freq\" 2>/dev/null)\"; "
            + "echo \"scaling_max=$(cat \"$p/scaling_max_freq\" 2>/dev/null)\"; "
            + "echo \"governor=$(cat \"$p/scaling_governor\" 2>/dev/null)\"; "
            + "echo \"avail_gov=$(cat \"$p/scaling_available_governors\" 2>/dev/null)\"; "
            + "echo \"avail_freq=$(cat \"$p/scaling_available_frequencies\" 2>/dev/null)\"; "
            + "done";

    private static final String HYPERCOOL_CHECK_CMD =
            "for f in /proc/[0-9]*/cmdline; do "
            + "c=$(tr '\\0' ' ' < \"$f\" 2>/dev/null); "
            + "case \"$c\" in *hypercool/common/cpu_watch.sh*|*hypercool/common/rr_watch.sh*) echo \"${f#/proc/}\" | cut -d/ -f1 ;; esac; "
            + "done | head -n 1";

    private final ShellExecutor shell;
    private volatile Map<Integer, HardwareModels.CpuTarget> stockSnapshot;
    private volatile List<HardwareModels.CpuCluster> lastClusters = Collections.emptyList();

    public CpuRepository(ShellExecutor shell) {
        this.shell = shell;
    }

    public List<HardwareModels.CpuCluster> readClusters() {
        if (!shell.isRootAvailable()) {
            return Collections.emptyList();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_POLICIES_CMD, ShellExecutor.DEFAULT_TIMEOUT_MS);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return Collections.emptyList();
        }
        List<HardwareModels.CpuCluster> clusters = CpuParser.parsePolicies(res.stdout);
        if (!clusters.isEmpty()) {
            lastClusters = clusters;
            if (stockSnapshot == null) {
                Map<Integer, HardwareModels.CpuTarget> snap = new LinkedHashMap<>();
                for (HardwareModels.CpuCluster c : clusters) {
                    snap.put(c.policyId, new HardwareModels.CpuTarget(
                            c.policyId,
                            c.governor,
                            c.scalingMinKhz,
                            c.scalingMaxKhz
                    ));
                }
                stockSnapshot = Collections.unmodifiableMap(snap);
            }
        }
        return clusters;
    }

    public Map<Integer, HardwareModels.CpuTarget> getStockSnapshot() {
        return stockSnapshot;
    }

    public boolean applyCluster(int policyId, String governor, long minKhz, long maxKhz) {
        if (!shell.isRootAvailable() || policyId < 0 || policyId > 64) {
            return false;
        }
        if (minKhz <= 0L || maxKhz <= 0L || minKhz > maxKhz) {
            return false;
        }
        if (governor != null && !governor.isEmpty() && !CommandSanitizer.isValidGovernor(governor)) {
            return false;
        }
        String base = "/sys/devices/system/cpu/cpufreq/policy" + policyId;
        String minPath = base + "/scaling_min_freq";
        String maxPath = base + "/scaling_max_freq";
        String govPath = base + "/scaling_governor";
        if (!CommandSanitizer.isValidSysfsPath(minPath)
                || !CommandSanitizer.isValidSysfsPath(maxPath)
                || !CommandSanitizer.isValidSysfsPath(govPath)) {
            return false;
        }

        long oldMin = -1L;
        for (HardwareModels.CpuCluster c : lastClusters) {
            if (c.policyId == policyId) {
                oldMin = c.scalingMinKhz;
                break;
            }
        }
        boolean writeMinFirst = (oldMin > 0L && maxKhz < oldMin);

        StringBuilder cmd = new StringBuilder();
        cmd.append("chmod u+w ").append(minPath).append(' ').append(maxPath).append(' ').append(govPath).append(" 2>/dev/null; ");
        if (governor != null && !governor.isEmpty()) {
            cmd.append("echo ").append(governor).append(" > ").append(govPath).append(" 2>/dev/null; ");
        }
        if (writeMinFirst) {
            cmd.append("echo ").append(minKhz).append(" > ").append(minPath).append(" 2>/dev/null; ");
            cmd.append("echo ").append(maxKhz).append(" > ").append(maxPath).append(" 2>/dev/null");
        } else {
            cmd.append("echo ").append(maxKhz).append(" > ").append(maxPath).append(" 2>/dev/null; ");
            cmd.append("echo ").append(minKhz).append(" > ").append(minPath).append(" 2>/dev/null");
        }
        return shell.exec(cmd.toString(), ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean applyGlobalProfile(String preset) {
        List<HardwareModels.CpuCluster> clusters = lastClusters.isEmpty() ? readClusters() : lastClusters;
        if (clusters.isEmpty()) {
            return false;
        }
        Map<Integer, HardwareModels.CpuTarget> targets = CpuParser.computeProfileTargets(clusters, preset);
        boolean allOk = !targets.isEmpty();
        for (HardwareModels.CpuTarget t : targets.values()) {
            if (!applyCluster(t.policyId, t.governor, t.minKhz, t.maxKhz)) {
                allOk = false;
            }
        }
        return allOk;
    }

    public boolean restoreStock() {
        if (stockSnapshot == null || stockSnapshot.isEmpty()) {
            return applyGlobalProfile(CpuParser.PRESET_BALANCE);
        }
        boolean allOk = true;
        for (HardwareModels.CpuTarget t : stockSnapshot.values()) {
            if (!applyCluster(t.policyId, t.governor, t.minKhz, t.maxKhz)) {
                allOk = false;
            }
        }
        return allOk;
    }

    public boolean isHyperCoolActive() {
        if (!shell.isRootAvailable()) {
            return false;
        }
        ShellExecutor.ExecResult res = shell.exec(HYPERCOOL_CHECK_CMD, 2000L);
        return res.isSuccess() && !res.stdout.trim().isEmpty();
    }
}
