package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.Collections;
import java.util.List;

public final class GpuRepository {

    private static final String PATH_FIX_OPP = "/proc/gpufreqv2/fix_target_opp_index";
    private static final String PATH_GED_UPBOUND = "/sys/kernel/ged/hal/custom_upbound_gpu_freq";
    private static final String PATH_GED_BOOST = "/sys/kernel/ged/hal/custom_boost_gpu_freq";
    private static final String PATH_GED_UTIL = "/sys/kernel/ged/hal/gpu_utilization";
    private static final String PATH_GPUFREQ_STATUS = "/proc/gpufreqv2/gpufreq_status";
    private static final String PATH_OPP_TABLE = "/proc/gpufreqv2/gpu_working_opp_table";

    private static final String READ_MTK_CMD =
            "if [ -r " + PATH_GPUFREQ_STATUS + " ]; then "
            + "echo '===STATUS==='; cat " + PATH_GPUFREQ_STATUS + " 2>/dev/null; "
            + "echo '===UTIL==='; cat " + PATH_GED_UTIL + " 2>/dev/null; "
            + "echo '===UP==='; cat " + PATH_GED_UPBOUND + " 2>/dev/null; "
            + "echo '===BOOST==='; cat " + PATH_GED_BOOST + " 2>/dev/null; "
            + "echo '===FIX==='; cat " + PATH_FIX_OPP + " 2>/dev/null; "
            + "else "
            + "for d in /sys/class/devfreq/*gpu* /sys/class/devfreq/*mali* /sys/class/devfreq/*kgsl*; do "
            + "[ -d \"$d\" ] || continue; "
            + "echo '===DEVFREQ==='; "
            + "echo \"path=$d\"; "
            + "echo \"cur_freq=$(cat \"$d/cur_freq\" 2>/dev/null)\"; "
            + "echo \"min_freq=$(cat \"$d/min_freq\" 2>/dev/null)\"; "
            + "echo \"max_freq=$(cat \"$d/max_freq\" 2>/dev/null)\"; "
            + "echo \"governor=$(cat \"$d/governor\" 2>/dev/null)\"; "
            + "echo \"avail=$(cat \"$d/available_frequencies\" 2>/dev/null)\"; "
            + "break; "
            + "done; fi";

    private static final String MALI_MODULE_CHECK_CMD =
            "[ -d /data/adb/modules/Mediatek_Mali_GPU_Governor ] && [ ! -f /data/adb/modules/Mediatek_Mali_GPU_Governor/disable ] && echo 1 || echo 0";

    private final ShellExecutor shell;
    private volatile List<HardwareModels.GpuOppEntry> cachedOppTable = Collections.emptyList();

    public GpuRepository(ShellExecutor shell) {
        this.shell = shell;
    }

    public HardwareModels.GpuStatus readGpuStatus() {
        if (!shell.isRootAvailable()) {
            return HardwareModels.GpuStatus.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_MTK_CMD, ShellExecutor.DEFAULT_TIMEOUT_MS);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return HardwareModels.GpuStatus.unavailable();
        }
        String out = res.stdout;
        if (out.contains("===STATUS===")) {
            String status = extractSection(out, "===STATUS===", "===UTIL===");
            String util = extractSection(out, "===UTIL===", "===UP===");
            String up = extractSection(out, "===UP===", "===BOOST===");
            String boost = extractSection(out, "===BOOST===", "===FIX===");
            String fix = extractSection(out, "===FIX===", null);
            return GpuParser.parseGpufreqStatus(status, util, up, boost, fix);
        }
        if (out.contains("===DEVFREQ===")) {
            String body = extractSection(out, "===DEVFREQ===", null);
            return GpuParser.parseDevfreq(body);
        }
        return HardwareModels.GpuStatus.unavailable();
    }

    public List<HardwareModels.GpuOppEntry> readOppTable() {
        if (!cachedOppTable.isEmpty()) {
            return cachedOppTable;
        }
        if (!shell.isRootAvailable()) {
            return Collections.emptyList();
        }
        ShellExecutor.ExecResult res = shell.exec("cat " + PATH_OPP_TABLE + " 2>/dev/null", ShellExecutor.DEFAULT_TIMEOUT_MS);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return Collections.emptyList();
        }
        List<HardwareModels.GpuOppEntry> parsed = GpuParser.parseOppTable(res.stdout);
        if (!parsed.isEmpty()) {
            cachedOppTable = Collections.unmodifiableList(parsed);
        }
        return cachedOppTable;
    }

    public int getMaxOppIndex() {
        List<HardwareModels.GpuOppEntry> table = cachedOppTable.isEmpty() ? readOppTable() : cachedOppTable;
        if (table.isEmpty()) {
            return 64;
        }
        return table.get(table.size() - 1).index;
    }

    public boolean setDynamicBounds(int upboundOpp, int boostOpp) {
        if (!shell.isRootAvailable()) {
            return false;
        }
        int maxIdx = getMaxOppIndex();
        int safeUp = Math.max(0, Math.min(maxIdx, upboundOpp));
        int safeBoost = Math.max(safeUp, Math.min(maxIdx, boostOpp));
        String cmd = "echo -1 > " + PATH_FIX_OPP + " 2>/dev/null; "
                + "echo " + safeUp + " > " + PATH_GED_UPBOUND + " 2>/dev/null; "
                + "echo " + safeBoost + " > " + PATH_GED_BOOST + " 2>/dev/null";
        return shell.exec(cmd, ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean setFixedOpp(int oppIndex) {
        if (!shell.isRootAvailable()) {
            return false;
        }
        int maxIdx = getMaxOppIndex();
        if (oppIndex < -1 || oppIndex > maxIdx) {
            return false;
        }
        String cmd = "echo " + oppIndex + " > " + PATH_FIX_OPP + " 2>/dev/null";
        return shell.exec(cmd, ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean setDevfreqBounds(String devfreqPath, long minHz, long maxHz) {
        if (!shell.isRootAvailable() || !CommandSanitizer.isValidSysfsPath(devfreqPath)) {
            return false;
        }
        if (minHz <= 0L || maxHz <= 0L || minHz > maxHz) {
            return false;
        }
        String cmd = "echo " + maxHz + " > " + devfreqPath + "/max_freq 2>/dev/null; "
                + "echo " + minHz + " > " + devfreqPath + "/min_freq 2>/dev/null";
        return shell.exec(cmd, ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean resetAuto() {
        if (!shell.isRootAvailable()) {
            return false;
        }
        int maxIdx = getMaxOppIndex();
        String cmd = "echo -1 > " + PATH_FIX_OPP + " 2>/dev/null; "
                + "echo 0 > " + PATH_GED_UPBOUND + " 2>/dev/null; "
                + "echo " + maxIdx + " > " + PATH_GED_BOOST + " 2>/dev/null";
        return shell.exec(cmd, ShellExecutor.DEFAULT_TIMEOUT_MS).isSuccess();
    }

    public boolean isMaliGovernorModuleActive() {
        if (!shell.isRootAvailable()) {
            return false;
        }
        ShellExecutor.ExecResult res = shell.exec(MALI_MODULE_CHECK_CMD, 2000L);
        return res.isSuccess() && "1".equals(res.stdout.trim());
    }

    static String extractSection(String text, String startMarker, String endMarker) {
        int start = text.indexOf(startMarker);
        if (start < 0) {
            return "";
        }
        start += startMarker.length();
        int end = endMarker != null ? text.indexOf(endMarker, start) : text.length();
        if (end < 0) {
            end = text.length();
        }
        return text.substring(start, end).trim();
    }
}
