package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Runtime experimental kernel, MediaTek Dimensity (GED/FPSGO/DVFSRC), VM/MGLRU,
 * scheduler (uclamp/EAS), TCP/UFS, and Android Framework tuning controls.
 * All writes are runtime-only and reset cleanly on device reboot.
 */
public final class ExperimentalTweaksEngine {

    private static final String PATH_MGLRU = "/sys/kernel/mm/lru_gen/enabled";
    private static final String PATH_THP = "/sys/kernel/mm/transparent_hugepage/enabled";
    private static final String PATH_UCLAMP_MIN = "/dev/cpuctl/top-app/cpu.uclamp.min";
    private static final String PATH_UCLAMP_LAT = "/dev/cpuctl/top-app/cpu.uclamp.latency_sensitive";
    private static final String PATH_EAS = "/proc/sys/kernel/sched_energy_aware";
    private static final String PATH_VM_VFS = "/proc/sys/vm/vfs_cache_pressure";
    private static final String PATH_VM_CLUSTER = "/proc/sys/vm/page-cluster";
    private static final String PATH_VM_DIRTY = "/proc/sys/vm/dirty_ratio";
    private static final String PATH_VM_DIRTY_BG = "/proc/sys/vm/dirty_background_ratio";

    private static final String PATH_GED_BOOST = "/sys/kernel/ged/hal/gpu_boost_level";
    private static final String PATH_GED_FBO = "/sys/kernel/ged/hal/frame_base_optimize";
    private static final String PATH_FPSGO_TA = "/sys/kernel/fpsgo/fbt/boost_ta";
    private static final String PATH_FPSGO_VIP = "/sys/kernel/fpsgo/fbt/boost_VIP";
    private static final String PATH_FPSGO_CEIL = "/sys/kernel/fpsgo/fbt/enable_ceiling";
    private static final String PATH_DVFSRC_DIR = "/sys/class/devfreq/mtk-dvfsrc-devfreq";

    private static final String PATH_TCP_TFO = "/proc/sys/net/ipv4/tcp_fastopen";
    private static final String PATH_TCP_ECN = "/proc/sys/net/ipv4/tcp_ecn";
    private static final String PATH_TCP_LOWLAT = "/proc/sys/net/ipv4/tcp_low_latency";

    private static final String READ_STATE_CMD =
            "if [ -r " + PATH_MGLRU + " ]; then echo 'lru_gen_exists=1'; printf 'lru_gen=%s\\n' \"$(cat " + PATH_MGLRU + " 2>/dev/null)\"; else echo 'lru_gen_exists=0'; fi; "
            + "if [ -r " + PATH_THP + " ]; then echo 'thp_exists=1'; printf 'thp=%s\\n' \"$(cat " + PATH_THP + " 2>/dev/null)\"; else echo 'thp_exists=0'; fi; "
            + "if [ -r " + PATH_UCLAMP_MIN + " ]; then echo 'uclamp_exists=1'; printf 'uclamp_min=%s\\n' \"$(cat " + PATH_UCLAMP_MIN + " 2>/dev/null)\"; printf 'uclamp_lat=%s\\n' \"$(cat " + PATH_UCLAMP_LAT + " 2>/dev/null)\"; else echo 'uclamp_exists=0'; fi; "
            + "if [ -r " + PATH_EAS + " ]; then echo 'eas_exists=1'; printf 'eas=%s\\n' \"$(cat " + PATH_EAS + " 2>/dev/null)\"; else echo 'eas_exists=0'; fi; "
            + "printf 'vm_vfs=%s\\n' \"$(cat " + PATH_VM_VFS + " 2>/dev/null)\"; "
            + "printf 'vm_cluster=%s\\n' \"$(cat " + PATH_VM_CLUSTER + " 2>/dev/null)\"; "
            + "printf 'vm_dirty=%s\\n' \"$(cat " + PATH_VM_DIRTY + " 2>/dev/null)\"; "
            + "printf 'vm_dirty_bg=%s\\n' \"$(cat " + PATH_VM_DIRTY_BG + " 2>/dev/null)\"; "
            + "if [ -r " + PATH_GED_BOOST + " ]; then echo 'ged_boost_exists=1'; printf 'ged_boost=%s\\n' \"$(cat " + PATH_GED_BOOST + " 2>/dev/null)\"; else echo 'ged_boost_exists=0'; fi; "
            + "if [ -r " + PATH_GED_FBO + " ]; then echo 'ged_fbo_exists=1'; printf 'ged_fbo=%s\\n' \"$(cat " + PATH_GED_FBO + " 2>/dev/null)\"; else echo 'ged_fbo_exists=0'; fi; "
            + "if [ -r " + PATH_FPSGO_TA + " ]; then echo 'fpsgo_ta_exists=1'; printf 'fpsgo_ta=%s\\n' \"$(cat " + PATH_FPSGO_TA + " 2>/dev/null)\"; else echo 'fpsgo_ta_exists=0'; fi; "
            + "if [ -r " + PATH_FPSGO_VIP + " ]; then echo 'fpsgo_vip_exists=1'; printf 'fpsgo_vip=%s\\n' \"$(cat " + PATH_FPSGO_VIP + " 2>/dev/null)\"; else echo 'fpsgo_vip_exists=0'; fi; "
            + "if [ -r " + PATH_FPSGO_CEIL + " ]; then echo 'fpsgo_ceil_exists=1'; printf 'fpsgo_ceil=%s\\n' \"$(cat " + PATH_FPSGO_CEIL + " 2>/dev/null)\"; else echo 'fpsgo_ceil_exists=0'; fi; "
            + "if [ -r " + PATH_DVFSRC_DIR + "/available_frequencies ]; then "
            + "echo 'dvfsrc_exists=1'; "
            + "printf 'dvfsrc_avail=%s\\n' \"$(cat " + PATH_DVFSRC_DIR + "/available_frequencies 2>/dev/null)\"; "
            + "printf 'dvfsrc_min=%s\\n' \"$(cat " + PATH_DVFSRC_DIR + "/min_freq 2>/dev/null)\"; "
            + "printf 'dvfsrc_cur=%s\\n' \"$(cat " + PATH_DVFSRC_DIR + "/cur_freq 2>/dev/null)\"; "
            + "else echo 'dvfsrc_exists=0'; fi; "
            + "printf 'tcp_tfo=%s\\n' \"$(cat " + PATH_TCP_TFO + " 2>/dev/null)\"; "
            + "printf 'tcp_ecn=%s\\n' \"$(cat " + PATH_TCP_ECN + " 2>/dev/null)\"; "
            + "printf 'tcp_lowlat=%s\\n' \"$(cat " + PATH_TCP_LOWLAT + " 2>/dev/null)\"; "
            + "bdev=''; for b in /sys/block/sdc /sys/block/sda /sys/block/mmcblk0; do if [ -r \"$b/queue/iostats\" ]; then bdev=\"$b\"; break; fi; done; "
            + "printf 'blk_dev=%s\\n' \"$bdev\"; "
            + "if [ -n \"$bdev\" ]; then "
            + "printf 'blk_iostats=%s\\n' \"$(cat \"$bdev/queue/iostats\" 2>/dev/null)\"; "
            + "printf 'blk_nomerges=%s\\n' \"$(cat \"$bdev/queue/nomerges\" 2>/dev/null)\"; "
            + "fi";

    private ExperimentalTweaksEngine() {
    }

    public static final class ActionResult {
        public final boolean success;
        public final String message;

        public ActionResult(boolean success, String message) {
            this.success = success;
            this.message = message != null ? message : "";
        }
    }

    public static final class ExperimentalState {
        public final boolean available;
        public final boolean hasMglru;
        public final boolean mglruEnabled;
        public final boolean hasThp;
        public final String thpMode;
        public final boolean hasTopAppUclamp;
        public final int topAppUclampMinPct;
        public final boolean topAppLatencySensitive;
        public final boolean hasEas;
        public final boolean easEnabled;
        public final int vfsCachePressure;
        public final int pageCluster;
        public final int dirtyRatio;
        public final int dirtyBackgroundRatio;
        public final boolean hasGedBoost;
        public final int gedGpuBoostLevel;
        public final boolean hasGedFrameBaseOpt;
        public final boolean gedFrameBaseOpt;
        public final boolean hasFpsgoBoostTa;
        public final boolean fpsgoBoostTa;
        public final boolean hasFpsgoBoostVip;
        public final boolean fpsgoBoostVip;
        public final boolean hasFpsgoCeiling;
        public final boolean fpsgoCeiling;
        public final boolean hasDvfsrc;
        public final List<Long> dvfsrcAvailFreqsHz;
        public final long dvfsrcMinFreqHz;
        public final long dvfsrcCurFreqHz;
        public final int tcpFastOpen;
        public final int tcpEcn;
        public final boolean tcpLowLatency;
        public final String blockDevPath;
        public final boolean blockIoStats;
        public final int blockNoMerges;

        public ExperimentalState(
                boolean available,
                boolean hasMglru,
                boolean mglruEnabled,
                boolean hasThp,
                String thpMode,
                boolean hasTopAppUclamp,
                int topAppUclampMinPct,
                boolean topAppLatencySensitive,
                boolean hasEas,
                boolean easEnabled,
                int vfsCachePressure,
                int pageCluster,
                int dirtyRatio,
                int dirtyBackgroundRatio,
                boolean hasGedBoost,
                int gedGpuBoostLevel,
                boolean hasGedFrameBaseOpt,
                boolean gedFrameBaseOpt,
                boolean hasFpsgoBoostTa,
                boolean fpsgoBoostTa,
                boolean hasFpsgoBoostVip,
                boolean fpsgoBoostVip,
                boolean hasFpsgoCeiling,
                boolean fpsgoCeiling,
                boolean hasDvfsrc,
                List<Long> dvfsrcAvailFreqsHz,
                long dvfsrcMinFreqHz,
                long dvfsrcCurFreqHz,
                int tcpFastOpen,
                int tcpEcn,
                boolean tcpLowLatency,
                String blockDevPath,
                boolean blockIoStats,
                int blockNoMerges) {
            this.available = available;
            this.hasMglru = hasMglru;
            this.mglruEnabled = mglruEnabled;
            this.hasThp = hasThp;
            this.thpMode = thpMode != null ? thpMode : "never";
            this.hasTopAppUclamp = hasTopAppUclamp;
            this.topAppUclampMinPct = topAppUclampMinPct;
            this.topAppLatencySensitive = topAppLatencySensitive;
            this.hasEas = hasEas;
            this.easEnabled = easEnabled;
            this.vfsCachePressure = vfsCachePressure;
            this.pageCluster = pageCluster;
            this.dirtyRatio = dirtyRatio;
            this.dirtyBackgroundRatio = dirtyBackgroundRatio;
            this.hasGedBoost = hasGedBoost;
            this.gedGpuBoostLevel = gedGpuBoostLevel;
            this.hasGedFrameBaseOpt = hasGedFrameBaseOpt;
            this.gedFrameBaseOpt = gedFrameBaseOpt;
            this.hasFpsgoBoostTa = hasFpsgoBoostTa;
            this.fpsgoBoostTa = fpsgoBoostTa;
            this.hasFpsgoBoostVip = hasFpsgoBoostVip;
            this.fpsgoBoostVip = fpsgoBoostVip;
            this.hasFpsgoCeiling = hasFpsgoCeiling;
            this.fpsgoCeiling = fpsgoCeiling;
            this.hasDvfsrc = hasDvfsrc;
            this.dvfsrcAvailFreqsHz = dvfsrcAvailFreqsHz != null
                    ? Collections.unmodifiableList(dvfsrcAvailFreqsHz)
                    : Collections.emptyList();
            this.dvfsrcMinFreqHz = dvfsrcMinFreqHz;
            this.dvfsrcCurFreqHz = dvfsrcCurFreqHz;
            this.tcpFastOpen = tcpFastOpen;
            this.tcpEcn = tcpEcn;
            this.tcpLowLatency = tcpLowLatency;
            this.blockDevPath = blockDevPath != null ? blockDevPath : "";
            this.blockIoStats = blockIoStats;
            this.blockNoMerges = blockNoMerges;
        }

        public static ExperimentalState unavailable() {
            return new ExperimentalState(
                    false,
                    false, false,
                    false, "never",
                    false, 0, false,
                    false, true,
                    80, 0, 40, 20,
                    false, -1,
                    false, false,
                    false, false,
                    false, false,
                    false, false,
                    false, Collections.emptyList(), 0L, 0L,
                    3, 2, false,
                    "", false, 0
            );
        }
    }

    public static ExperimentalState parseState(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return ExperimentalState.unavailable();
        }
        boolean hasMglru = false;
        boolean mglruOn = false;
        boolean hasThp = false;
        String thpMode = "never";
        boolean hasUclamp = false;
        int uclampMinPct = 0;
        boolean uclampLat = false;
        boolean hasEas = false;
        boolean easOn = true;
        int vmVfs = 80;
        int vmCluster = 0;
        int vmDirty = 40;
        int vmDirtyBg = 20;
        boolean hasGedBoost = false;
        int gedBoost = -1;
        boolean hasGedFbo = false;
        boolean gedFbo = false;
        boolean hasFpsgoTa = false;
        boolean fpsgoTa = false;
        boolean hasFpsgoVip = false;
        boolean fpsgoVip = false;
        boolean hasFpsgoCeil = false;
        boolean fpsgoCeil = false;
        boolean hasDvfsrc = false;
        List<Long> dvfsrcAvail = new ArrayList<>();
        long dvfsrcMin = 0L;
        long dvfsrcCur = 0L;
        int tcpTfo = 3;
        int tcpEcn = 2;
        boolean tcpLowLat = false;
        String blkDev = "";
        boolean blkIostats = false;
        int blkNoMerges = 0;

        for (String line : raw.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "lru_gen_exists":
                    hasMglru = "1".equals(v);
                    break;
                case "lru_gen":
                    mglruOn = parseHexOrInt(v) != 0;
                    break;
                case "thp_exists":
                    hasThp = "1".equals(v);
                    break;
                case "thp":
                    thpMode = parseBracketToken(v, "never");
                    break;
                case "uclamp_exists":
                    hasUclamp = "1".equals(v);
                    break;
                case "uclamp_min":
                    uclampMinPct = parseUclampPercent(v);
                    break;
                case "uclamp_lat":
                    uclampLat = "1".equals(v);
                    break;
                case "eas_exists":
                    hasEas = "1".equals(v);
                    break;
                case "eas":
                    easOn = !"0".equals(v);
                    break;
                case "vm_vfs":
                    vmVfs = CpuParser.parseIntSafe(v, 80);
                    break;
                case "vm_cluster":
                    vmCluster = CpuParser.parseIntSafe(v, 0);
                    break;
                case "vm_dirty":
                    vmDirty = CpuParser.parseIntSafe(v, 40);
                    break;
                case "vm_dirty_bg":
                    vmDirtyBg = CpuParser.parseIntSafe(v, 20);
                    break;
                case "ged_boost_exists":
                    hasGedBoost = "1".equals(v);
                    break;
                case "ged_boost":
                    gedBoost = CpuParser.parseIntSafe(v, -1);
                    break;
                case "ged_fbo_exists":
                    hasGedFbo = "1".equals(v);
                    break;
                case "ged_fbo":
                    gedFbo = "1".equals(v);
                    break;
                case "fpsgo_ta_exists":
                    hasFpsgoTa = "1".equals(v);
                    break;
                case "fpsgo_ta":
                    fpsgoTa = "1".equals(v);
                    break;
                case "fpsgo_vip_exists":
                    hasFpsgoVip = "1".equals(v);
                    break;
                case "fpsgo_vip":
                    fpsgoVip = "1".equals(v);
                    break;
                case "fpsgo_ceil_exists":
                    hasFpsgoCeil = "1".equals(v);
                    break;
                case "fpsgo_ceil":
                    fpsgoCeil = "1".equals(v);
                    break;
                case "dvfsrc_exists":
                    hasDvfsrc = "1".equals(v);
                    break;
                case "dvfsrc_avail":
                    for (String tok : v.split("\\s+")) {
                        long hz = CpuParser.parseLongSafe(tok, 0L);
                        if (hz > 0L) dvfsrcAvail.add(hz);
                    }
                    Collections.sort(dvfsrcAvail);
                    break;
                case "dvfsrc_min":
                    dvfsrcMin = CpuParser.parseLongSafe(v, 0L);
                    break;
                case "dvfsrc_cur":
                    dvfsrcCur = CpuParser.parseLongSafe(v, 0L);
                    break;
                case "tcp_tfo":
                    tcpTfo = CpuParser.parseIntSafe(v, 3);
                    break;
                case "tcp_ecn":
                    tcpEcn = CpuParser.parseIntSafe(v, 2);
                    break;
                case "tcp_lowlat":
                    tcpLowLat = "1".equals(v);
                    break;
                case "blk_dev":
                    blkDev = v;
                    break;
                case "blk_iostats":
                    blkIostats = "1".equals(v);
                    break;
                case "blk_nomerges":
                    blkNoMerges = CpuParser.parseIntSafe(v, 0);
                    break;
                default:
                    break;
            }
        }
        boolean avail = hasMglru || hasThp || hasUclamp || hasEas || hasGedBoost || hasDvfsrc || !blkDev.isEmpty();
        return new ExperimentalState(
                avail,
                hasMglru, mglruOn,
                hasThp, thpMode,
                hasUclamp, uclampMinPct, uclampLat,
                hasEas, easOn,
                vmVfs, vmCluster, vmDirty, vmDirtyBg,
                hasGedBoost, gedBoost,
                hasGedFbo, gedFbo,
                hasFpsgoTa, fpsgoTa,
                hasFpsgoVip, fpsgoVip,
                hasFpsgoCeil, fpsgoCeil,
                hasDvfsrc, dvfsrcAvail, dvfsrcMin, dvfsrcCur,
                tcpTfo, tcpEcn, tcpLowLat,
                blkDev, blkIostats, blkNoMerges
        );
    }

    public static ExperimentalState readState(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return ExperimentalState.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_STATE_CMD, 3000L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return ExperimentalState.unavailable();
        }
        return parseState(res.stdout);
    }

    public static boolean setMglruEnabled(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        String val = enabled ? "7" : "0";
        return shell.exec("if [ -w " + PATH_MGLRU + " ]; then echo " + val + " > " + PATH_MGLRU + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setThpMode(ShellExecutor shell, String mode) {
        if (!canRun(shell) || mode == null) return false;
        if (!"never".equals(mode) && !"madvise".equals(mode) && !"always".equals(mode)) {
            return false;
        }
        return shell.exec("if [ -w " + PATH_THP + " ]; then echo '" + mode + "' > " + PATH_THP + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setTopAppUclampMin(ShellExecutor shell, int pct) {
        if (!canRun(shell) || pct < 0 || pct > 100) return false;
        return shell.exec("if [ -w " + PATH_UCLAMP_MIN + " ]; then echo " + pct + " > " + PATH_UCLAMP_MIN + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setTopAppLatencySensitive(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_UCLAMP_LAT + " ]; then echo " + v + " > " + PATH_UCLAMP_LAT + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setEnergyAwareScheduling(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_EAS + " ]; then echo " + v + " > " + PATH_EAS + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setVmPageCluster(ShellExecutor shell, int cluster) {
        if (!canRun(shell) || cluster < 0 || cluster > 4) return false;
        return shell.exec("echo " + cluster + " > " + PATH_VM_CLUSTER, 2000L).isSuccess();
    }

    public static boolean setVfsCachePressure(ShellExecutor shell, int pressure) {
        if (!canRun(shell) || pressure < 10 || pressure > 300) return false;
        return shell.exec("echo " + pressure + " > " + PATH_VM_VFS, 2000L).isSuccess();
    }

    public static boolean setDirtyRatios(ShellExecutor shell, int dirtyRatio, int dirtyBgRatio) {
        if (!canRun(shell)) return false;
        if (dirtyRatio < 5 || dirtyRatio > 60 || dirtyBgRatio < 2 || dirtyBgRatio >= dirtyRatio) {
            return false;
        }
        String cmd = "echo " + dirtyBgRatio + " > " + PATH_VM_DIRTY_BG + " && echo " + dirtyRatio + " > " + PATH_VM_DIRTY;
        return shell.exec(cmd, 2000L).isSuccess();
    }

    public static boolean setGedGpuBoostLevel(ShellExecutor shell, int level) {
        if (!canRun(shell) || level < -1 || level > 100) return false;
        return shell.exec("if [ -w " + PATH_GED_BOOST + " ]; then echo " + level + " > " + PATH_GED_BOOST + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setGedFrameBaseOptimize(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_GED_FBO + " ]; then echo " + v + " > " + PATH_GED_FBO + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setFpsgoBoostTa(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_FPSGO_TA + " ]; then echo " + v + " > " + PATH_FPSGO_TA + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setFpsgoBoostVip(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_FPSGO_VIP + " ]; then echo " + v + " > " + PATH_FPSGO_VIP + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setFpsgoCeiling(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_FPSGO_CEIL + " ]; then echo " + v + " > " + PATH_FPSGO_CEIL + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setDvfsrcMinFreq(ShellExecutor shell, long freqHz) {
        if (!canRun(shell) || freqHz < 100_000_000L || freqHz > 20_000_000_000L) return false;
        String target = PATH_DVFSRC_DIR + "/min_freq";
        return shell.exec("if [ -w " + target + " ]; then echo " + freqHz + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setTcpFastOpen(ShellExecutor shell, int mode) {
        if (!canRun(shell) || (mode != 0 && mode != 1 && mode != 2 && mode != 3)) return false;
        return shell.exec("echo " + mode + " > " + PATH_TCP_TFO, 2000L).isSuccess();
    }

    public static boolean setTcpEcn(ShellExecutor shell, int mode) {
        if (!canRun(shell) || mode < 0 || mode > 2) return false;
        return shell.exec("echo " + mode + " > " + PATH_TCP_ECN, 2000L).isSuccess();
    }

    public static boolean setTcpLowLatency(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("echo " + v + " > " + PATH_TCP_LOWLAT, 2000L).isSuccess();
    }

    public static boolean setBlockIoStats(ShellExecutor shell, String blockDevPath, boolean enabled) {
        if (!canRun(shell) || !isValidBlockDev(blockDevPath)) return false;
        int v = enabled ? 1 : 0;
        String target = blockDevPath + "/queue/iostats";
        return shell.exec("if [ -w " + target + " ]; then echo " + v + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setBlockNoMerges(ShellExecutor shell, String blockDevPath, int mode) {
        if (!canRun(shell) || !isValidBlockDev(blockDevPath) || mode < 0 || mode > 2) return false;
        String target = blockDevPath + "/queue/nomerges";
        return shell.exec("if [ -w " + target + " ]; then echo " + mode + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static ActionResult runFstrim(ShellExecutor shell) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для запуска TRIM");
        }
        ShellExecutor.ExecResult res = shell.exec("sm fstrim 2>&1", 20_000L);
        if (res.isSuccess()) {
            return new ActionResult(true, "UFS TRIM (sm fstrim) выполнен успешно");
        }
        return new ActionResult(false, "Ошибка sm fstrim: " + (res.stdout.isEmpty() ? res.stderr : res.stdout));
    }

    public static boolean setThermalHalOverride(ShellExecutor shell, boolean overrideNone) {
        if (!canRun(shell)) return false;
        String cmd = overrideNone ? "cmd thermalservice override-status 0" : "cmd thermalservice reset";
        return shell.exec(cmd, 2500L).isSuccess();
    }

    public static boolean setFixedPerformanceMode(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        String cmd = "cmd power set-fixed-performance-mode-enabled " + (enabled ? "true" : "false");
        return shell.exec(cmd, 2500L).isSuccess();
    }

    public static boolean setDisableHwOverlays(ShellExecutor shell, boolean disableHwc) {
        if (!canRun(shell)) return false;
        int flag = disableHwc ? 1 : 0;
        return shell.exec("service call SurfaceFlinger 1008 i32 " + flag, 2500L).isSuccess();
    }

    public static ActionResult resetAllToStock(ShellExecutor shell, String blockDevPath, long dvfsrcLowestHz) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для сброса");
        }
        StringBuilder sb = new StringBuilder();
        sb.append("[ -w ").append(PATH_UCLAMP_MIN).append(" ] && echo 0 > ").append(PATH_UCLAMP_MIN).append("; ");
        sb.append("[ -w ").append(PATH_UCLAMP_LAT).append(" ] && echo 0 > ").append(PATH_UCLAMP_LAT).append("; ");
        sb.append("[ -w ").append(PATH_EAS).append(" ] && echo 1 > ").append(PATH_EAS).append("; ");
        sb.append("[ -w ").append(PATH_MGLRU).append(" ] && echo 0 > ").append(PATH_MGLRU).append("; ");
        sb.append("[ -w ").append(PATH_THP).append(" ] && echo 'never' > ").append(PATH_THP).append("; ");
        sb.append("echo 80 > ").append(PATH_VM_VFS).append(" 2>/dev/null; ");
        sb.append("echo 0 > ").append(PATH_VM_CLUSTER).append(" 2>/dev/null; ");
        sb.append("echo 20 > ").append(PATH_VM_DIRTY_BG).append(" 2>/dev/null; ");
        sb.append("echo 40 > ").append(PATH_VM_DIRTY).append(" 2>/dev/null; ");
        sb.append("[ -w ").append(PATH_GED_BOOST).append(" ] && echo -1 > ").append(PATH_GED_BOOST).append("; ");
        sb.append("[ -w ").append(PATH_GED_FBO).append(" ] && echo 0 > ").append(PATH_GED_FBO).append("; ");
        sb.append("[ -w ").append(PATH_FPSGO_TA).append(" ] && echo 0 > ").append(PATH_FPSGO_TA).append("; ");
        sb.append("[ -w ").append(PATH_FPSGO_VIP).append(" ] && echo 0 > ").append(PATH_FPSGO_VIP).append("; ");
        sb.append("[ -w ").append(PATH_FPSGO_CEIL).append(" ] && echo 0 > ").append(PATH_FPSGO_CEIL).append("; ");
        if (dvfsrcLowestHz >= 100_000_000L && dvfsrcLowestHz <= 20_000_000_000L) {
            sb.append("[ -w ").append(PATH_DVFSRC_DIR).append("/min_freq ] && echo ")
                    .append(dvfsrcLowestHz).append(" > ").append(PATH_DVFSRC_DIR).append("/min_freq; ");
        }
        sb.append("echo 3 > ").append(PATH_TCP_TFO).append(" 2>/dev/null; ");
        sb.append("echo 2 > ").append(PATH_TCP_ECN).append(" 2>/dev/null; ");
        sb.append("echo 1 > ").append(PATH_TCP_LOWLAT).append(" 2>/dev/null; ");
        if (isValidBlockDev(blockDevPath)) {
            sb.append("[ -w ").append(blockDevPath).append("/queue/iostats ] && echo 0 > ").append(blockDevPath).append("/queue/iostats; ");
            sb.append("[ -w ").append(blockDevPath).append("/queue/nomerges ] && echo 0 > ").append(blockDevPath).append("/queue/nomerges; ");
        }
        sb.append("cmd thermalservice reset 2>/dev/null; ");
        sb.append("cmd power set-fixed-performance-mode-enabled false 2>/dev/null; ");
        sb.append("service call SurfaceFlinger 1008 i32 0 >/dev/null 2>&1; true");

        boolean ok = shell.exec(sb.toString(), 5000L).isSuccess();
        return new ActionResult(ok, ok ? "Все экспериментальные параметры возвращены к стоку" : "Ошибка сброса параметров");
    }

    private static boolean canRun(ShellExecutor shell) {
        return shell != null && shell.isRootAvailable();
    }

    private static boolean isValidBlockDev(String path) {
        return path != null && path.startsWith("/sys/block/") && CommandSanitizer.isValidSysfsPath(path);
    }

    private static int parseHexOrInt(String v) {
        if (v == null || v.isEmpty()) return 0;
        String s = v.trim().toLowerCase(Locale.US);
        try {
            if (s.startsWith("0x")) {
                return Integer.parseInt(s.substring(2), 16);
            }
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return "y".equals(s) ? 1 : 0;
        }
    }

    private static String parseBracketToken(String line, String fallback) {
        if (line == null) return fallback;
        for (String tok : line.split("\\s+")) {
            if (tok.startsWith("[") && tok.endsWith("]") && tok.length() > 2) {
                return tok.substring(1, tok.length() - 1);
            }
        }
        return fallback;
    }

    private static int parseUclampPercent(String v) {
        if (v == null || v.trim().isEmpty()) return 0;
        try {
            float f = Float.parseFloat(v.trim());
            return Math.max(0, Math.min(100, Math.round(f)));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
