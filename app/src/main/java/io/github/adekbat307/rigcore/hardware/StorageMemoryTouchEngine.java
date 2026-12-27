package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.Locale;

/**
 * Runtime tuning engine for:
 * 1. Touch Boost & Screen Responsiveness (/dev/cpuctl/{touch,display}, Xiaomi touch_dev, Android input settings)
 * 2. Flash Storage Optimization (UFS 4.0 clkscale/clkgate/auto_hibern8/WriteBooster, F2FS /data GC/discard/cp, blk-mq)
 * 3. RAM & Memory Management (compact_memory, MGLRU min_ttl_ms, watermark_scale_factor, min_free_kbytes, max_cached_processes)
 *
 * All writes are runtime-only and safe for temporary root sessions (reset cleanly on reboot).
 */
public final class StorageMemoryTouchEngine {

    private static final String PATH_TOUCH_UCLAMP_MIN = "/dev/cpuctl/touch/cpu.uclamp.min";
    private static final String PATH_TOUCH_UCLAMP_LAT = "/dev/cpuctl/touch/cpu.uclamp.latency_sensitive";
    private static final String PATH_DISP_UCLAMP_MIN = "/dev/cpuctl/display/cpu.uclamp.min";
    private static final String PATH_DISP_UCLAMP_LAT = "/dev/cpuctl/display/cpu.uclamp.latency_sensitive";
    private static final String PATH_TOUCH_DOZE = "/sys/class/touch/touch_dev/touch_doze_analysis";
    private static final String PATH_TOUCH_SMOOTH = "/sys/class/touch/touch_dev/touch_thp_smooth";
    private static final String PATH_FPSGO_TA = "/sys/kernel/fpsgo/fbt/boost_ta";

    private static final String PATH_MGLRU_ENABLED = "/sys/kernel/mm/lru_gen/enabled";
    private static final String PATH_MGLRU_TTL = "/sys/kernel/mm/lru_gen/min_ttl_ms";
    private static final String PATH_VM_WM_SCALE = "/proc/sys/vm/watermark_scale_factor";
    private static final String PATH_VM_MIN_FREE = "/proc/sys/vm/min_free_kbytes";
    private static final String PATH_VM_DIRTY_WB = "/proc/sys/vm/dirty_writeback_centisecs";
    private static final String PATH_VM_COMPACT = "/proc/sys/vm/compact_memory";

    private static final String READ_STATE_CMD =
            "if [ -r " + PATH_TOUCH_UCLAMP_MIN + " ]; then echo 'touch_uclamp_exists=1'; "
            + "printf 'touch_uclamp_min=%s\\n' \"$(cat " + PATH_TOUCH_UCLAMP_MIN + " 2>/dev/null)\"; "
            + "printf 'touch_uclamp_lat=%s\\n' \"$(cat " + PATH_TOUCH_UCLAMP_LAT + " 2>/dev/null)\"; else echo 'touch_uclamp_exists=0'; fi; "
            + "if [ -r " + PATH_DISP_UCLAMP_MIN + " ]; then echo 'disp_uclamp_exists=1'; "
            + "printf 'disp_uclamp_min=%s\\n' \"$(cat " + PATH_DISP_UCLAMP_MIN + " 2>/dev/null)\"; "
            + "printf 'disp_uclamp_lat=%s\\n' \"$(cat " + PATH_DISP_UCLAMP_LAT + " 2>/dev/null)\"; else echo 'disp_uclamp_exists=0'; fi; "
            + "if [ -d /sys/class/touch/touch_dev ]; then echo 'touch_dev_exists=1'; "
            + "printf 'touch_doze=%s\\n' \"$(cat " + PATH_TOUCH_DOZE + " 2>/dev/null)\"; "
            + "printf 'touch_smooth=%s\\n' \"$(cat " + PATH_TOUCH_SMOOTH + " 2>/dev/null)\"; else echo 'touch_dev_exists=0'; fi; "
            + "printf 'touch_boost_svc=%s\\n' \"$(getprop init.svc.touch_boost 2>/dev/null)\"; "
            + "printf 'mi_speed_touch=%s\\n' \"$(settings get system cloud_turbo_sched_enable_speed_touch 2>/dev/null)\"; "
            + "printf 'long_press_ms=%s\\n' \"$(settings get secure long_press_timeout 2>/dev/null)\"; "
            + "ud=''; for d in /sys/devices/platform/soc/*ufshci* /sys/bus/platform/devices/*ufshci*; do "
            + "if [ -r \"$d/clkscale_enable\" ] || [ -r \"$d/auto_hibern8\" ] || [ -r \"$d/wb_on\" ]; then ud=\"$d\"; break; fi; done; "
            + "printf 'ufs_dir=%s\\n' \"$ud\"; "
            + "if [ -n \"$ud\" ]; then "
            + "printf 'ufs_clkscale=%s\\n' \"$(cat \"$ud/clkscale_enable\" 2>/dev/null)\"; "
            + "printf 'ufs_clkgate=%s\\n' \"$(cat \"$ud/clkgate_enable\" 2>/dev/null)\"; "
            + "printf 'ufs_ah8=%s\\n' \"$(cat \"$ud/auto_hibern8\" 2>/dev/null)\"; "
            + "printf 'ufs_wb_on=%s\\n' \"$(cat \"$ud/wb_on\" 2>/dev/null)\"; "
            + "printf 'ufs_wb_flush=%s\\n' \"$(cat \"$ud/enable_wb_buf_flush\" 2>/dev/null)\"; "
            + "printf 'ufs_wb_avail=%s\\n' \"$(cat \"$ud/attributes/wb_avail_buf\" 2>/dev/null)\"; "
            + "printf 'ufs_health_a=%s\\n' \"$(cat \"$ud/health_descriptor/life_time_estimation_a\" 2>/dev/null)\"; "
            + "df=$(ls -d \"$ud\"/devfreq/* 2>/dev/null | head -n 1); "
            + "if [ -n \"$df\" ]; then "
            + "printf 'ufs_cur_hz=%s\\n' \"$(cat \"$df/cur_freq\" 2>/dev/null)\"; "
            + "printf 'ufs_max_hz=%s\\n' \"$(cat \"$df/max_freq\" 2>/dev/null)\"; fi; "
            + "fi; "
            + "f2=''; data_dev=$(mount 2>/dev/null | awk '$3==\"/data\"{print $1; exit}'); "
            + "base_dev=$(basename \"$data_dev\" 2>/dev/null); "
            + "if [ -n \"$base_dev\" ] && [ -d \"/sys/fs/f2fs/$base_dev\" ]; then f2=\"/sys/fs/f2fs/$base_dev\"; "
            + "else for fd in /sys/fs/f2fs/dm-* /sys/fs/f2fs/sd*; do if [ -r \"$fd/gc_urgent\" ]; then f2=\"$fd\"; break; fi; done; fi; "
            + "printf 'f2fs_dir=%s\\n' \"$f2\"; "
            + "if [ -n \"$f2\" ]; then "
            + "printf 'f2fs_gc_urgent=%s\\n' \"$(cat \"$f2/gc_urgent\" 2>/dev/null)\"; "
            + "printf 'f2fs_discard_gran=%s\\n' \"$(cat \"$f2/discard_granularity\" 2>/dev/null)\"; "
            + "printf 'f2fs_cp_int=%s\\n' \"$(cat \"$f2/cp_interval\" 2>/dev/null)\"; fi; "
            + "bdev=''; for b in /sys/block/sdc /sys/block/sda /sys/block/mmcblk0; do if [ -r \"$b/queue/rq_affinity\" ]; then bdev=\"$b\"; break; fi; done; "
            + "printf 'blk_dev=%s\\n' \"$bdev\"; "
            + "if [ -n \"$bdev\" ]; then "
            + "printf 'blk_rq_aff=%s\\n' \"$(cat \"$bdev/queue/rq_affinity\" 2>/dev/null)\"; "
            + "printf 'blk_nr_req=%s\\n' \"$(cat \"$bdev/queue/nr_requests\" 2>/dev/null)\"; fi; "
            + "if [ -r " + PATH_MGLRU_TTL + " ]; then echo 'lru_ttl_exists=1'; printf 'lru_min_ttl=%s\\n' \"$(cat " + PATH_MGLRU_TTL + " 2>/dev/null)\"; else echo 'lru_ttl_exists=0'; fi; "
            + "printf 'vm_wm_scale=%s\\n' \"$(cat " + PATH_VM_WM_SCALE + " 2>/dev/null)\"; "
            + "printf 'vm_min_free=%s\\n' \"$(cat " + PATH_VM_MIN_FREE + " 2>/dev/null)\"; "
            + "printf 'vm_dirty_wb=%s\\n' \"$(cat " + PATH_VM_DIRTY_WB + " 2>/dev/null)\"; "
            + "printf 'am_max_cached=%s\\n' \"$(device_config get activity_manager max_cached_processes 2>/dev/null)\"";

    private StorageMemoryTouchEngine() {
    }

    public static final class ActionResult {
        public final boolean success;
        public final String message;

        public ActionResult(boolean success, String message) {
            this.success = success;
            this.message = message != null ? message : "";
        }
    }

    public static final class TuningState {
        public final boolean available;

        // Touch Boost
        public final boolean hasTouchUclamp;
        public final int touchUclampMinPct;
        public final boolean touchLatencySensitive;
        public final boolean hasDisplayUclamp;
        public final int displayUclampMinPct;
        public final boolean displayLatencySensitive;
        public final boolean hasTouchDev;
        public final boolean touchDozeAnalysis;
        public final boolean touchSmooth;
        public final boolean touchBoostDaemonRunning;
        public final boolean miSpeedTouch;
        public final int longPressTimeoutMs;

        // UFS Flash
        public final String ufsDir;
        public final boolean ufsClkScale;
        public final boolean ufsClkGate;
        public final int ufsAutoHibern8Us;
        public final boolean ufsWbOn;
        public final boolean ufsWbFlushEn;
        public final int ufsWbAvailPct;
        public final int ufsLifeTimeEstA;
        public final int ufsCurMhz;
        public final int ufsMaxMhz;

        // F2FS & Block
        public final String f2fsDir;
        public final int f2fsGcUrgent;
        public final int f2fsDiscardGranularity;
        public final int f2fsCpIntervalSec;
        public final String blockDevPath;
        public final int blockRqAffinity;
        public final int blockNrRequests;

        // RAM / VM
        public final boolean hasLruMinTtl;
        public final int lruMinTtlMs;
        public final int watermarkScaleFactor;
        public final int minFreeKbytes;
        public final int dirtyWritebackCs;
        public final int maxCachedProcesses;

        public TuningState(
                boolean available,
                boolean hasTouchUclamp,
                int touchUclampMinPct,
                boolean touchLatencySensitive,
                boolean hasDisplayUclamp,
                int displayUclampMinPct,
                boolean displayLatencySensitive,
                boolean hasTouchDev,
                boolean touchDozeAnalysis,
                boolean touchSmooth,
                boolean touchBoostDaemonRunning,
                boolean miSpeedTouch,
                int longPressTimeoutMs,
                String ufsDir,
                boolean ufsClkScale,
                boolean ufsClkGate,
                int ufsAutoHibern8Us,
                boolean ufsWbOn,
                boolean ufsWbFlushEn,
                int ufsWbAvailPct,
                int ufsLifeTimeEstA,
                int ufsCurMhz,
                int ufsMaxMhz,
                String f2fsDir,
                int f2fsGcUrgent,
                int f2fsDiscardGranularity,
                int f2fsCpIntervalSec,
                String blockDevPath,
                int blockRqAffinity,
                int blockNrRequests,
                boolean hasLruMinTtl,
                int lruMinTtlMs,
                int watermarkScaleFactor,
                int minFreeKbytes,
                int dirtyWritebackCs,
                int maxCachedProcesses) {
            this.available = available;
            this.hasTouchUclamp = hasTouchUclamp;
            this.touchUclampMinPct = touchUclampMinPct;
            this.touchLatencySensitive = touchLatencySensitive;
            this.hasDisplayUclamp = hasDisplayUclamp;
            this.displayUclampMinPct = displayUclampMinPct;
            this.displayLatencySensitive = displayLatencySensitive;
            this.hasTouchDev = hasTouchDev;
            this.touchDozeAnalysis = touchDozeAnalysis;
            this.touchSmooth = touchSmooth;
            this.touchBoostDaemonRunning = touchBoostDaemonRunning;
            this.miSpeedTouch = miSpeedTouch;
            this.longPressTimeoutMs = longPressTimeoutMs;
            this.ufsDir = ufsDir != null ? ufsDir : "";
            this.ufsClkScale = ufsClkScale;
            this.ufsClkGate = ufsClkGate;
            this.ufsAutoHibern8Us = ufsAutoHibern8Us;
            this.ufsWbOn = ufsWbOn;
            this.ufsWbFlushEn = ufsWbFlushEn;
            this.ufsWbAvailPct = ufsWbAvailPct;
            this.ufsLifeTimeEstA = ufsLifeTimeEstA;
            this.ufsCurMhz = ufsCurMhz;
            this.ufsMaxMhz = ufsMaxMhz;
            this.f2fsDir = f2fsDir != null ? f2fsDir : "";
            this.f2fsGcUrgent = f2fsGcUrgent;
            this.f2fsDiscardGranularity = f2fsDiscardGranularity;
            this.f2fsCpIntervalSec = f2fsCpIntervalSec;
            this.blockDevPath = blockDevPath != null ? blockDevPath : "";
            this.blockRqAffinity = blockRqAffinity;
            this.blockNrRequests = blockNrRequests;
            this.hasLruMinTtl = hasLruMinTtl;
            this.lruMinTtlMs = lruMinTtlMs;
            this.watermarkScaleFactor = watermarkScaleFactor;
            this.minFreeKbytes = minFreeKbytes;
            this.dirtyWritebackCs = dirtyWritebackCs;
            this.maxCachedProcesses = maxCachedProcesses;
        }

        public static TuningState unavailable() {
            return new TuningState(
                    false,
                    false, 0, false,
                    false, 0, false,
                    false, true, false, false, false, 400,
                    "", true, true, 2000, true, false, 0, 0, 0, 0,
                    "", 0, 16, 30,
                    "", 1, 63,
                    false, 0, 50, 13533, 6000, 0
            );
        }

        public boolean isTouchTurboActive() {
            return touchUclampMinPct >= 30 || (touchLatencySensitive && displayLatencySensitive);
        }

        public boolean isUfsTurboActive() {
            return !ufsDir.isEmpty() && (!ufsClkScale || ufsAutoHibern8Us == 0);
        }

        public String formatUfsHealthLabel() {
            if (ufsLifeTimeEstA <= 0) return "н/д";
            if (ufsLifeTimeEstA <= 10) {
                int lo = Math.max(0, (ufsLifeTimeEstA - 1) * 10);
                int hi = ufsLifeTimeEstA * 10;
                return "износ " + lo + "-" + hi + "%";
            }
            return "критич. (>100%)";
        }
    }

    public static TuningState parseState(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return TuningState.unavailable();
        }
        boolean hasTouchUclamp = false;
        int touchUclampMin = 0;
        boolean touchLat = false;
        boolean hasDispUclamp = false;
        int dispUclampMin = 0;
        boolean dispLat = false;
        boolean hasTouchDev = false;
        boolean touchDoze = true;
        boolean touchSmooth = false;
        boolean touchSvc = false;
        boolean miSpeedTouch = false;
        int longPressMs = 400;

        String ufsDir = "";
        boolean ufsClkScale = true;
        boolean ufsClkGate = true;
        int ufsAh8 = 2000;
        boolean ufsWbOn = true;
        boolean ufsWbFlush = false;
        int ufsWbAvailPct = 0;
        int ufsHealthA = 0;
        int ufsCurMhz = 0;
        int ufsMaxMhz = 0;

        String f2fsDir = "";
        int f2fsGc = 0;
        int f2fsDisc = 16;
        int f2fsCp = 30;
        String blkDev = "";
        int blkRqAff = 1;
        int blkNrReq = 63;

        boolean hasLruTtl = false;
        int lruTtl = 0;
        int vmWm = 50;
        int vmMinFree = 13533;
        int vmDirtyWb = 6000;
        int amMaxCached = 0;

        for (String line : raw.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "touch_uclamp_exists": hasTouchUclamp = "1".equals(v); break;
                case "touch_uclamp_min": touchUclampMin = parsePercent(v); break;
                case "touch_uclamp_lat": touchLat = "1".equals(v); break;
                case "disp_uclamp_exists": hasDispUclamp = "1".equals(v); break;
                case "disp_uclamp_min": dispUclampMin = parsePercent(v); break;
                case "disp_uclamp_lat": dispLat = "1".equals(v); break;
                case "touch_dev_exists": hasTouchDev = "1".equals(v); break;
                case "touch_doze": touchDoze = !"0".equals(v); break;
                case "touch_smooth": touchSmooth = "1".equals(v); break;
                case "touch_boost_svc": touchSvc = "running".equalsIgnoreCase(v); break;
                case "mi_speed_touch": miSpeedTouch = "true".equalsIgnoreCase(v) || "1".equals(v); break;
                case "long_press_ms": {
                    int ms = CpuParser.parseIntSafe(v, 400);
                    if (ms >= 100 && ms <= 2000) longPressMs = ms;
                    break;
                }
                case "ufs_dir": ufsDir = v; break;
                case "ufs_clkscale": ufsClkScale = !"0".equals(v); break;
                case "ufs_clkgate": ufsClkGate = !"0".equals(v); break;
                case "ufs_ah8": ufsAh8 = CpuParser.parseIntSafe(v, 2000); break;
                case "ufs_wb_on": ufsWbOn = !"0".equals(v); break;
                case "ufs_wb_flush": ufsWbFlush = "1".equals(v); break;
                case "ufs_wb_avail": {
                    // UFS spec: 0x00..0x0A represents 0%..100% in 10% steps
                    int step = parseHexOrInt(v);
                    if (step >= 0 && step <= 10) ufsWbAvailPct = step * 10;
                    break;
                }
                case "ufs_health_a": ufsHealthA = parseHexOrInt(v); break;
                case "ufs_cur_hz": ufsCurMhz = hzToMhz(CpuParser.parseLongSafe(v, 0L)); break;
                case "ufs_max_hz": ufsMaxMhz = hzToMhz(CpuParser.parseLongSafe(v, 0L)); break;
                case "f2fs_dir": f2fsDir = v; break;
                case "f2fs_gc_urgent": f2fsGc = CpuParser.parseIntSafe(v, 0); break;
                case "f2fs_discard_gran": f2fsDisc = CpuParser.parseIntSafe(v, 16); break;
                case "f2fs_cp_int": f2fsCp = CpuParser.parseIntSafe(v, 30); break;
                case "blk_dev": blkDev = v; break;
                case "blk_rq_aff": blkRqAff = CpuParser.parseIntSafe(v, 1); break;
                case "blk_nr_req": blkNrReq = CpuParser.parseIntSafe(v, 63); break;
                case "lru_ttl_exists": hasLruTtl = "1".equals(v); break;
                case "lru_min_ttl": lruTtl = CpuParser.parseIntSafe(v, 0); break;
                case "vm_wm_scale": vmWm = CpuParser.parseIntSafe(v, 50); break;
                case "vm_min_free": vmMinFree = CpuParser.parseIntSafe(v, 13533); break;
                case "vm_dirty_wb": vmDirtyWb = CpuParser.parseIntSafe(v, 6000); break;
                case "am_max_cached": {
                    int mc = CpuParser.parseIntSafe(v, 0);
                    if (mc > 0) amMaxCached = mc;
                    break;
                }
                default:
                    break;
            }
        }
        boolean avail = hasTouchUclamp || hasDispUclamp || !ufsDir.isEmpty() || !f2fsDir.isEmpty() || !blkDev.isEmpty();
        return new TuningState(
                avail,
                hasTouchUclamp, touchUclampMin, touchLat,
                hasDispUclamp, dispUclampMin, dispLat,
                hasTouchDev, touchDoze, touchSmooth, touchSvc, miSpeedTouch, longPressMs,
                ufsDir, ufsClkScale, ufsClkGate, ufsAh8, ufsWbOn, ufsWbFlush, ufsWbAvailPct, ufsHealthA, ufsCurMhz, ufsMaxMhz,
                f2fsDir, f2fsGc, f2fsDisc, f2fsCp,
                blkDev, blkRqAff, blkNrReq,
                hasLruTtl, lruTtl, vmWm, vmMinFree, vmDirtyWb, amMaxCached
        );
    }

    public static TuningState readState(ShellExecutor shell) {
        if (!canRun(shell)) {
            return TuningState.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_STATE_CMD, 3500L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return TuningState.unavailable();
        }
        return parseState(res.stdout);
    }

    // ---- 1. TOUCH BOOST & SCREEN RESPONSIVENESS ----

    public static boolean setTouchUclampMin(ShellExecutor shell, int pct) {
        if (!canRun(shell) || pct < 0 || pct > 100) return false;
        return shell.exec("if [ -w " + PATH_TOUCH_UCLAMP_MIN + " ]; then echo " + pct + " > " + PATH_TOUCH_UCLAMP_MIN + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setTouchLatencySensitive(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_TOUCH_UCLAMP_LAT + " ]; then echo " + v + " > " + PATH_TOUCH_UCLAMP_LAT + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setDisplayUclampMin(ShellExecutor shell, int pct) {
        if (!canRun(shell) || pct < 0 || pct > 100) return false;
        return shell.exec("if [ -w " + PATH_DISP_UCLAMP_MIN + " ]; then echo " + pct + " > " + PATH_DISP_UCLAMP_MIN + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setDisplayLatencySensitive(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_DISP_UCLAMP_LAT + " ]; then echo " + v + " > " + PATH_DISP_UCLAMP_LAT + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setTouchDozeAnalysis(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        int v = enabled ? 1 : 0;
        return shell.exec("if [ -w " + PATH_TOUCH_DOZE + " ]; then echo " + v + " > " + PATH_TOUCH_DOZE + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setMiSpeedTouch(ShellExecutor shell, boolean enabled) {
        if (!canRun(shell)) return false;
        return shell.exec("settings put system cloud_turbo_sched_enable_speed_touch " + (enabled ? "true" : "false"), 2000L).isSuccess();
    }

    public static boolean setLongPressTimeoutMs(ShellExecutor shell, int ms) {
        if (!canRun(shell) || ms < 150 || ms > 1000) return false;
        return shell.exec("settings put secure long_press_timeout " + ms, 2000L).isSuccess();
    }

    public static ActionResult applyTouchTurboPreset(ShellExecutor shell, boolean enableTurbo) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для Тач-буста");
        }
        String cmd;
        if (enableTurbo) {
            cmd = "[ -w " + PATH_TOUCH_UCLAMP_MIN + " ] && echo 40 > " + PATH_TOUCH_UCLAMP_MIN + "; "
                    + "[ -w " + PATH_TOUCH_UCLAMP_LAT + " ] && echo 1 > " + PATH_TOUCH_UCLAMP_LAT + "; "
                    + "[ -w " + PATH_DISP_UCLAMP_MIN + " ] && echo 25 > " + PATH_DISP_UCLAMP_MIN + "; "
                    + "[ -w " + PATH_DISP_UCLAMP_LAT + " ] && echo 1 > " + PATH_DISP_UCLAMP_LAT + "; "
                    + "[ -w " + PATH_TOUCH_DOZE + " ] && echo 0 > " + PATH_TOUCH_DOZE + "; "
                    + "[ -w " + PATH_FPSGO_TA + " ] && echo 1 > " + PATH_FPSGO_TA + "; "
                    + "settings put system cloud_turbo_sched_enable_speed_touch true 2>/dev/null; "
                    + "settings put secure long_press_timeout 250 2>/dev/null; true";
        } else {
            cmd = "[ -w " + PATH_TOUCH_UCLAMP_MIN + " ] && echo 0 > " + PATH_TOUCH_UCLAMP_MIN + "; "
                    + "[ -w " + PATH_TOUCH_UCLAMP_LAT + " ] && echo 0 > " + PATH_TOUCH_UCLAMP_LAT + "; "
                    + "[ -w " + PATH_DISP_UCLAMP_MIN + " ] && echo 0 > " + PATH_DISP_UCLAMP_MIN + "; "
                    + "[ -w " + PATH_DISP_UCLAMP_LAT + " ] && echo 0 > " + PATH_DISP_UCLAMP_LAT + "; "
                    + "[ -w " + PATH_TOUCH_DOZE + " ] && echo 1 > " + PATH_TOUCH_DOZE + "; "
                    + "[ -w " + PATH_FPSGO_TA + " ] && echo 0 > " + PATH_FPSGO_TA + "; "
                    + "settings put system cloud_turbo_sched_enable_speed_touch false 2>/dev/null; "
                    + "settings put secure long_press_timeout 400 2>/dev/null; true";
        }
        boolean ok = shell.exec(cmd, 3500L).isSuccess();
        return new ActionResult(ok, enableTurbo
                ? "Турбо-тач ВКЛ: touch 40% + display 25% + Speed Touch + 250мс"
                : "Тач-буст возвращён к стоку");
    }

    // ---- 2. UFS 4.0 FLASH & F2FS STORAGE OPTIMIZATION ----

    public static boolean setUfsClkScale(ShellExecutor shell, String ufsDir, boolean enabled) {
        if (!canRun(shell) || !isValidUfsDir(ufsDir)) return false;
        int v = enabled ? 1 : 0;
        String target = ufsDir + "/clkscale_enable";
        return shell.exec("if [ -w " + target + " ]; then echo " + v + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setUfsClkGate(ShellExecutor shell, String ufsDir, boolean enabled) {
        if (!canRun(shell) || !isValidUfsDir(ufsDir)) return false;
        int v = enabled ? 1 : 0;
        String target = ufsDir + "/clkgate_enable";
        return shell.exec("if [ -w " + target + " ]; then echo " + v + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setUfsAutoHibern8(ShellExecutor shell, String ufsDir, int us) {
        if (!canRun(shell) || !isValidUfsDir(ufsDir) || us < 0 || us > 100_000) return false;
        String target = ufsDir + "/auto_hibern8";
        return shell.exec("if [ -w " + target + " ]; then echo " + us + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setUfsWriteBooster(ShellExecutor shell, String ufsDir, boolean enabled) {
        if (!canRun(shell) || !isValidUfsDir(ufsDir)) return false;
        int v = enabled ? 1 : 0;
        String target = ufsDir + "/wb_on";
        return shell.exec("if [ -w " + target + " ]; then echo " + v + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setUfsWbBufFlush(ShellExecutor shell, String ufsDir, boolean enabled) {
        if (!canRun(shell) || !isValidUfsDir(ufsDir)) return false;
        int v = enabled ? 1 : 0;
        String target = ufsDir + "/enable_wb_buf_flush";
        return shell.exec("if [ -w " + target + " ]; then echo " + v + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setF2fsGcUrgent(ShellExecutor shell, String f2fsDir, int mode) {
        if (!canRun(shell) || !isValidF2fsDir(f2fsDir) || mode < 0 || mode > 2) return false;
        String target = f2fsDir + "/gc_urgent";
        return shell.exec("if [ -w " + target + " ]; then echo " + mode + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setF2fsDiscardGranularity(ShellExecutor shell, String f2fsDir, int blocks) {
        if (!canRun(shell) || !isValidF2fsDir(f2fsDir) || blocks < 1 || blocks > 512) return false;
        String target = f2fsDir + "/discard_granularity";
        return shell.exec("if [ -w " + target + " ]; then echo " + blocks + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setF2fsCpInterval(ShellExecutor shell, String f2fsDir, int sec) {
        if (!canRun(shell) || !isValidF2fsDir(f2fsDir) || sec < 15 || sec > 300) return false;
        String target = f2fsDir + "/cp_interval";
        return shell.exec("if [ -w " + target + " ]; then echo " + sec + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setBlockRqAffinity(ShellExecutor shell, String blockDevPath, int mode) {
        if (!canRun(shell) || !isValidBlockDev(blockDevPath) || mode < 0 || mode > 2) return false;
        String target = blockDevPath + "/queue/rq_affinity";
        return shell.exec("if [ -w " + target + " ]; then echo " + mode + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setBlockNrRequests(ShellExecutor shell, String blockDevPath, int depth) {
        if (!canRun(shell) || !isValidBlockDev(blockDevPath) || depth < 16 || depth > 256) return false;
        String target = blockDevPath + "/queue/nr_requests";
        return shell.exec("if [ -w " + target + " ]; then echo " + depth + " > " + target + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static ActionResult applyUfsTurboPreset(
            ShellExecutor shell,
            String ufsDir,
            String f2fsDir,
            String blockDevPath,
            boolean enableTurbo) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для оптимизации UFS");
        }
        StringBuilder sb = new StringBuilder();
        if (isValidUfsDir(ufsDir)) {
            if (enableTurbo) {
                sb.append("[ -w ").append(ufsDir).append("/clkscale_enable ] && echo 0 > ").append(ufsDir).append("/clkscale_enable; ");
                sb.append("[ -w ").append(ufsDir).append("/clkgate_enable ] && echo 0 > ").append(ufsDir).append("/clkgate_enable; ");
                sb.append("[ -w ").append(ufsDir).append("/auto_hibern8 ] && echo 0 > ").append(ufsDir).append("/auto_hibern8; ");
                sb.append("[ -w ").append(ufsDir).append("/wb_on ] && echo 1 > ").append(ufsDir).append("/wb_on; ");
                sb.append("[ -w ").append(ufsDir).append("/enable_wb_buf_flush ] && echo 1 > ").append(ufsDir).append("/enable_wb_buf_flush; ");
            } else {
                sb.append("[ -w ").append(ufsDir).append("/clkscale_enable ] && echo 1 > ").append(ufsDir).append("/clkscale_enable; ");
                sb.append("[ -w ").append(ufsDir).append("/clkgate_enable ] && echo 1 > ").append(ufsDir).append("/clkgate_enable; ");
                sb.append("[ -w ").append(ufsDir).append("/auto_hibern8 ] && echo 2000 > ").append(ufsDir).append("/auto_hibern8; ");
                sb.append("[ -w ").append(ufsDir).append("/wb_on ] && echo 1 > ").append(ufsDir).append("/wb_on; ");
                sb.append("[ -w ").append(ufsDir).append("/enable_wb_buf_flush ] && echo 0 > ").append(ufsDir).append("/enable_wb_buf_flush; ");
            }
        }
        if (isValidF2fsDir(f2fsDir)) {
            sb.append("[ -w ").append(f2fsDir).append("/cp_interval ] && echo ").append(enableTurbo ? 60 : 30).append(" > ").append(f2fsDir).append("/cp_interval; ");
            sb.append("[ -w ").append(f2fsDir).append("/discard_granularity ] && echo ").append(enableTurbo ? 64 : 16).append(" > ").append(f2fsDir).append("/discard_granularity; ");
            sb.append("[ -w ").append(f2fsDir).append("/gc_urgent ] && echo 0 > ").append(f2fsDir).append("/gc_urgent; ");
        }
        if (isValidBlockDev(blockDevPath)) {
            sb.append("[ -w ").append(blockDevPath).append("/queue/scheduler ] && echo 'none' > ").append(blockDevPath).append("/queue/scheduler 2>/dev/null; ");
            sb.append("[ -w ").append(blockDevPath).append("/queue/read_ahead_kb ] && echo ").append(enableTurbo ? 512 : 1024).append(" > ").append(blockDevPath).append("/queue/read_ahead_kb; ");
            sb.append("[ -w ").append(blockDevPath).append("/queue/rq_affinity ] && echo ").append(enableTurbo ? 2 : 1).append(" > ").append(blockDevPath).append("/queue/rq_affinity; ");
            sb.append("[ -w ").append(blockDevPath).append("/queue/iostats ] && echo 0 > ").append(blockDevPath).append("/queue/iostats; ");
        }
        sb.append("true");
        boolean ok = shell.exec(sb.toString(), 4000L).isSuccess();
        return new ActionResult(ok, enableTurbo
                ? "Турбо UFS ВКЛ: макс. шина + AH8=0 + WriteBooster + rq_affinity=2 + F2FS"
                : "Настройки флеш-памяти UFS и F2FS возвращены к стоку");
    }

    public static ActionResult runBgDexopt(ShellExecutor shell) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для оптимизации ART");
        }
        ShellExecutor.ExecResult res = shell.exec("cmd package bg-dexopt-job 2>&1", 15_000L);
        if (res.isSuccess()) {
            return new ActionResult(true, "ART оптимизация (bg-dexopt-job) запущена/выполнена");
        }
        return new ActionResult(false, "Ошибка ART dexopt: " + (res.stdout.isEmpty() ? res.stderr : res.stdout));
    }

    // ---- 3. RAM & MEMORY MANAGEMENT ----

    public static ActionResult compactMemory(ShellExecutor shell) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для дефрагментации ОЗУ");
        }
        boolean ok = shell.exec("if [ -w " + PATH_VM_COMPACT + " ]; then echo 1 > " + PATH_VM_COMPACT + "; else exit 1; fi", 6000L).isSuccess();
        return new ActionResult(ok, ok
                ? "Дефрагментация ОЗУ (compact_memory) выполнена"
                : "Узел compact_memory недоступен");
    }

    public static boolean setLruMinTtlMs(ShellExecutor shell, int ms) {
        if (!canRun(shell) || ms < 0 || ms > 10_000) return false;
        return shell.exec("if [ -w " + PATH_MGLRU_TTL + " ]; then echo " + ms + " > " + PATH_MGLRU_TTL + "; else exit 1; fi", 2000L).isSuccess();
    }

    public static boolean setWatermarkScaleFactor(ShellExecutor shell, int factor) {
        if (!canRun(shell) || factor < 10 || factor > 500) return false;
        return shell.exec("echo " + factor + " > " + PATH_VM_WM_SCALE, 2000L).isSuccess();
    }

    public static boolean setMinFreeKbytes(ShellExecutor shell, int kb) {
        if (!canRun(shell) || kb < 4096 || kb > 131072) return false;
        return shell.exec("echo " + kb + " > " + PATH_VM_MIN_FREE, 2000L).isSuccess();
    }

    public static boolean setDirtyWritebackCs(ShellExecutor shell, int cs) {
        if (!canRun(shell) || cs < 100 || cs > 6000) return false;
        return shell.exec("echo " + cs + " > " + PATH_VM_DIRTY_WB, 2000L).isSuccess();
    }

    public static boolean setMaxCachedProcesses(ShellExecutor shell, int count) {
        if (!canRun(shell) || count < 0 || count > 256) return false;
        if (count == 0) {
            return shell.exec("device_config delete activity_manager max_cached_processes", 2500L).isSuccess();
        }
        return shell.exec("device_config put activity_manager max_cached_processes " + count, 2500L).isSuccess();
    }

    public static ActionResult applyRamProfile(ShellExecutor shell, String profile) {
        if (!canRun(shell)) {
            return new ActionResult(false, "Требуется Root для профилей ОЗУ");
        }
        String mode = profile != null ? profile.trim().toUpperCase(Locale.US) : "STOCK";
        String cmd;
        String msg;
        if ("GAMING".equals(mode)) {
            cmd = "[ -w " + PATH_MGLRU_ENABLED + " ] && echo 7 > " + PATH_MGLRU_ENABLED + "; "
                    + "[ -w " + PATH_MGLRU_TTL + " ] && echo 1000 > " + PATH_MGLRU_TTL + "; "
                    + "echo 100 > " + PATH_VM_WM_SCALE + " 2>/dev/null; "
                    + "echo 32768 > " + PATH_VM_MIN_FREE + " 2>/dev/null; "
                    + "echo 80 > /proc/sys/vm/swappiness 2>/dev/null; "
                    + "echo 0 > /proc/sys/vm/page-cluster 2>/dev/null; "
                    + "echo 5 > /proc/sys/vm/dirty_background_ratio 2>/dev/null; "
                    + "echo 15 > /proc/sys/vm/dirty_ratio 2>/dev/null; "
                    + "echo 100 > /proc/sys/vm/vfs_cache_pressure 2>/dev/null; "
                    + "device_config put activity_manager max_cached_processes 32 2>/dev/null; "
                    + "[ -w " + PATH_VM_COMPACT + " ] && echo 1 > " + PATH_VM_COMPACT + "; true";
            msg = "Профиль ОЗУ «Игры»: MGLRU 1000мс + watermark 100 + dirty 15/5 + дефрагм.";
        } else if ("MULTITASK".equals(mode)) {
            cmd = "[ -w " + PATH_MGLRU_ENABLED + " ] && echo 7 > " + PATH_MGLRU_ENABLED + "; "
                    + "[ -w " + PATH_MGLRU_TTL + " ] && echo 3000 > " + PATH_MGLRU_TTL + "; "
                    + "echo 50 > " + PATH_VM_WM_SCALE + " 2>/dev/null; "
                    + "echo 16384 > " + PATH_VM_MIN_FREE + " 2>/dev/null; "
                    + "echo 140 > /proc/sys/vm/swappiness 2>/dev/null; "
                    + "echo 0 > /proc/sys/vm/page-cluster 2>/dev/null; "
                    + "echo 10 > /proc/sys/vm/dirty_background_ratio 2>/dev/null; "
                    + "echo 25 > /proc/sys/vm/dirty_ratio 2>/dev/null; "
                    + "echo 80 > /proc/sys/vm/vfs_cache_pressure 2>/dev/null; "
                    + "device_config put activity_manager max_cached_processes 128 2>/dev/null; true";
            msg = "Профиль ОЗУ «Многозадачность»: MGLRU 3000мс + swappiness 140 + 128 фоновых";
        } else {
            cmd = "[ -w " + PATH_MGLRU_ENABLED + " ] && echo 0 > " + PATH_MGLRU_ENABLED + "; "
                    + "[ -w " + PATH_MGLRU_TTL + " ] && echo 0 > " + PATH_MGLRU_TTL + "; "
                    + "echo 50 > " + PATH_VM_WM_SCALE + " 2>/dev/null; "
                    + "echo 13533 > " + PATH_VM_MIN_FREE + " 2>/dev/null; "
                    + "echo 150 > /proc/sys/vm/swappiness 2>/dev/null; "
                    + "echo 0 > /proc/sys/vm/page-cluster 2>/dev/null; "
                    + "echo 20 > /proc/sys/vm/dirty_background_ratio 2>/dev/null; "
                    + "echo 40 > /proc/sys/vm/dirty_ratio 2>/dev/null; "
                    + "echo 80 > /proc/sys/vm/vfs_cache_pressure 2>/dev/null; "
                    + "device_config delete activity_manager max_cached_processes 2>/dev/null; true";
            msg = "Настройки ОЗУ возвращены к стоку";
        }
        boolean ok = shell.exec(cmd, 6000L).isSuccess();
        return new ActionResult(ok, ok ? msg : "Ошибка применения профиля ОЗУ");
    }

    private static boolean canRun(ShellExecutor shell) {
        return shell != null && shell.isRootAvailable();
    }

    private static boolean isValidUfsDir(String path) {
        return path != null
                && (path.startsWith("/sys/devices/") || path.startsWith("/sys/bus/"))
                && path.contains("ufs")
                && CommandSanitizer.isValidSysfsPath(path);
    }

    private static boolean isValidF2fsDir(String path) {
        return path != null
                && path.startsWith("/sys/fs/f2fs/")
                && CommandSanitizer.isValidSysfsPath(path);
    }

    private static boolean isValidBlockDev(String path) {
        return path != null
                && path.startsWith("/sys/block/")
                && CommandSanitizer.isValidSysfsPath(path);
    }

    private static int parsePercent(String v) {
        if (v == null || v.trim().isEmpty()) return 0;
        try {
            return Math.max(0, Math.min(100, Math.round(Float.parseFloat(v.trim()))));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static int parseHexOrInt(String v) {
        if (v == null || v.trim().isEmpty()) return 0;
        String s = v.trim().toLowerCase(Locale.US);
        try {
            if (s.startsWith("0x")) {
                return Integer.parseInt(s.substring(2), 16);
            }
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static int hzToMhz(long hz) {
        if (hz <= 0L) return 0;
        if (hz > 10_000_000L) return (int) Math.round(hz / 1_000_000.0);
        if (hz > 10_000L) return (int) Math.round(hz / 1000.0);
        return (int) hz;
    }
}
