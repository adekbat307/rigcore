package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.PresetCatalog;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Runtime kernel and system tweaks (I/O scheduler, read-ahead, TCP congestion,
 * Android animation scale, MediaTek FPSGO) plus 1-tap PhonePreset orchestrator.
 * All changes are runtime-only and safe for temporary root sessions.
 */
public final class SystemTweaksEngine {

    private static final Pattern SAFE_TOKEN = Pattern.compile("^[a-zA-Z0-9_-]{1,32}$");
    private static final String PATH_FPSGO_ENABLE = "/sys/kernel/fpsgo/common/fpsgo_enable";

    private static final String READ_TWEAKS_CMD =
            "printf 'tcp_avail=%s\\n' \"$(cat /proc/sys/net/ipv4/tcp_available_congestion_control 2>/dev/null)\"; "
            + "printf 'tcp_cur=%s\\n' \"$(cat /proc/sys/net/ipv4/tcp_congestion_control 2>/dev/null)\"; "
            + "io_dev=''; "
            + "for b in /sys/block/sdc /sys/block/sda /sys/block/mmcblk0 /sys/block/dm-0; do "
            + "if [ -r \"$b/queue/scheduler\" ]; then io_dev=\"$b\"; break; fi; done; "
            + "printf 'io_dev=%s\\n' \"$io_dev\"; "
            + "if [ -n \"$io_dev\" ]; then "
            + "printf 'io_sched=%s\\n' \"$(cat \"$io_dev/queue/scheduler\" 2>/dev/null)\"; "
            + "printf 'io_ra=%s\\n' \"$(cat \"$io_dev/queue/read_ahead_kb\" 2>/dev/null)\"; "
            + "fi; "
            + "printf 'anim_win=%s\\n' \"$(settings get global window_animation_scale 2>/dev/null)\"; "
            + "if [ -r " + PATH_FPSGO_ENABLE + " ]; then "
            + "echo 'fpsgo_exists=1'; printf 'fpsgo_val=%s\\n' \"$(cat " + PATH_FPSGO_ENABLE + " 2>/dev/null)\"; "
            + "else echo 'fpsgo_exists=0'; fi";

    private SystemTweaksEngine() {
    }

    public static final class TweaksState {
        public final boolean available;
        public final String activeTcp;
        public final List<String> availableTcp;
        public final String blockDevicePath;
        public final String activeIoScheduler;
        public final List<String> availableIoSchedulers;
        public final int readAheadKb;
        public final float animScale;
        public final boolean hasFpsgo;
        public final boolean fpsgoEnabled;

        public TweaksState(
                boolean available,
                String activeTcp,
                List<String> availableTcp,
                String blockDevicePath,
                String activeIoScheduler,
                List<String> availableIoSchedulers,
                int readAheadKb,
                float animScale,
                boolean hasFpsgo,
                boolean fpsgoEnabled) {
            this.available = available;
            this.activeTcp = activeTcp != null ? activeTcp : "";
            this.availableTcp = availableTcp != null ? Collections.unmodifiableList(availableTcp) : Collections.emptyList();
            this.blockDevicePath = blockDevicePath != null ? blockDevicePath : "";
            this.activeIoScheduler = activeIoScheduler != null ? activeIoScheduler : "";
            this.availableIoSchedulers = availableIoSchedulers != null
                    ? Collections.unmodifiableList(availableIoSchedulers)
                    : Collections.emptyList();
            this.readAheadKb = readAheadKb;
            this.animScale = animScale;
            this.hasFpsgo = hasFpsgo;
            this.fpsgoEnabled = fpsgoEnabled;
        }

        public static TweaksState unavailable() {
            return new TweaksState(false, "", Collections.emptyList(), "", "", Collections.emptyList(), 128, 1.0f, false, false);
        }
    }

    public static final class PresetApplyResult {
        public final boolean success;
        public final String summary;
        public final ThermalControlEngine.ThermalProfile appliedThermal;

        public PresetApplyResult(boolean success, String summary, ThermalControlEngine.ThermalProfile appliedThermal) {
            this.success = success;
            this.summary = summary != null ? summary : "";
            this.appliedThermal = appliedThermal != null ? appliedThermal : ThermalControlEngine.ThermalProfile.STOCK;
        }
    }

    public static TweaksState parseState(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return TweaksState.unavailable();
        }
        String tcpCur = "";
        List<String> tcpAvail = new ArrayList<>();
        String ioDev = "";
        String ioActive = "";
        List<String> ioAvail = new ArrayList<>();
        int raKb = 128;
        float anim = 1.0f;
        boolean hasFpsgo = false;
        boolean fpsgoOn = false;

        for (String line : raw.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "tcp_cur":
                    tcpCur = v;
                    break;
                case "tcp_avail":
                    for (String tok : v.split("\\s+")) {
                        if (SAFE_TOKEN.matcher(tok).matches()) tcpAvail.add(tok);
                    }
                    break;
                case "io_dev":
                    ioDev = v;
                    break;
                case "io_sched":
                    for (String tok : v.split("\\s+")) {
                        if (tok.startsWith("[") && tok.endsWith("]") && tok.length() > 2) {
                            String clean = tok.substring(1, tok.length() - 1);
                            if (SAFE_TOKEN.matcher(clean).matches()) {
                                ioActive = clean;
                                ioAvail.add(clean);
                            }
                        } else if (SAFE_TOKEN.matcher(tok).matches()) {
                            ioAvail.add(tok);
                        }
                    }
                    break;
                case "io_ra":
                    raKb = CpuParser.parseIntSafe(v, 128);
                    break;
                case "anim_win":
                    try {
                        float f = Float.parseFloat(v);
                        if (f >= 0f && f <= 5f) anim = f;
                    } catch (NumberFormatException ignored) {
                    }
                    break;
                case "fpsgo_exists":
                    hasFpsgo = "1".equals(v);
                    break;
                case "fpsgo_val":
                    fpsgoOn = "1".equals(v);
                    break;
                default:
                    break;
            }
        }
        boolean avail = !tcpAvail.isEmpty() || !ioAvail.isEmpty() || hasFpsgo;
        return new TweaksState(avail, tcpCur, tcpAvail, ioDev, ioActive, ioAvail, raKb, anim, hasFpsgo, fpsgoOn);
    }

    public static TweaksState readState(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return TweaksState.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_TWEAKS_CMD, 2500L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return TweaksState.unavailable();
        }
        return parseState(res.stdout);
    }

    public static boolean setIoScheduler(ShellExecutor shell, String blockDevicePath, String scheduler) {
        if (shell == null || !shell.isRootAvailable()) return false;
        if (blockDevicePath == null || !blockDevicePath.startsWith("/sys/block/")
                || !CommandSanitizer.isValidSysfsPath(blockDevicePath)) {
            return false;
        }
        if (scheduler == null || !SAFE_TOKEN.matcher(scheduler).matches()) {
            return false;
        }
        String target = blockDevicePath + "/queue/scheduler";
        String cmd = "if [ -w " + target + " ]; then echo '" + scheduler + "' > " + target + "; else exit 1; fi";
        return shell.exec(cmd, 2000L).isSuccess();
    }

    public static boolean setReadAheadKb(ShellExecutor shell, String blockDevicePath, int kb) {
        if (shell == null || !shell.isRootAvailable()) return false;
        if (blockDevicePath == null || !blockDevicePath.startsWith("/sys/block/")
                || !CommandSanitizer.isValidSysfsPath(blockDevicePath)) {
            return false;
        }
        if (kb < 32 || kb > 4096) return false;
        String target = blockDevicePath + "/queue/read_ahead_kb";
        String cmd = "if [ -w " + target + " ]; then echo " + kb + " > " + target + "; else exit 1; fi";
        return shell.exec(cmd, 2000L).isSuccess();
    }

    public static boolean setTcpCongestion(ShellExecutor shell, String algo) {
        if (shell == null || !shell.isRootAvailable()) return false;
        if (algo == null || !SAFE_TOKEN.matcher(algo).matches()) return false;
        String cmd = "echo '" + algo + "' > /proc/sys/net/ipv4/tcp_congestion_control";
        return shell.exec(cmd, 2000L).isSuccess();
    }

    public static boolean setAnimationScale(ShellExecutor shell, float scale) {
        if (shell == null || !shell.isRootAvailable()) return false;
        if (scale < 0f || scale > 2.0f) return false;
        String s = String.format(Locale.US, "%.2f", scale).replaceAll("0+$", "").replaceAll("\\.$", ".0");
        if (s.equals("0.0")) s = "0.0";
        String cmd = "settings put global window_animation_scale " + s + "; "
                + "settings put global transition_animation_scale " + s + "; "
                + "settings put global animator_duration_scale " + s;
        return shell.exec(cmd, 2500L).isSuccess();
    }

    public static boolean setFpsgoEnabled(ShellExecutor shell, boolean enabled) {
        if (shell == null || !shell.isRootAvailable()) return false;
        int v = enabled ? 1 : 0;
        String cmd = "if [ -w " + PATH_FPSGO_ENABLE + " ]; then echo " + v + " > " + PATH_FPSGO_ENABLE + "; else exit 1; fi";
        return shell.exec(cmd, 2000L).isSuccess();
    }

    public static PresetApplyResult applyPhonePreset(
            ShellExecutor shell,
            PresetCatalog.PhonePreset preset,
            HardwareModels.BatteryThermalStatus battery) {
        if (shell == null || !shell.isRootAvailable() || preset == null) {
            return new PresetApplyResult(false, "Требуется Root для применения шаблона телефона", ThermalControlEngine.ThermalProfile.STOCK);
        }

        List<String> notes = new ArrayList<>();

        // 1. CPU profile + GPU Auto
        boolean cpuOk = new CpuRepository(shell).applyGlobalProfile(preset.cpuPreset);
        if (cpuOk) {
            notes.add("CPU " + preset.cpuPreset);
        }
        new GpuRepository(shell).resetAuto();

        // 2. Display Refresh Rate
        if (ThermalStressEngine.setDisplayRefreshRate(shell, preset.refreshRateHz)) {
            notes.add(preset.refreshRateHz + " Гц");
        }

        // 3. Thermal profile
        ThermalControlEngine.ApplyResult tRes = ThermalControlEngine.applyProfile(shell, preset.thermalProfile);
        if (tRes.success) {
            notes.add("Термо: " + preset.thermalProfile.displayName);
        }
        if (preset.unlockBrightness) {
            ThermalControlEngine.clearBrightnessThermalCap(shell);
        }

        // 4. Animation scale + I/O + FPSGO
        setAnimationScale(shell, preset.animScale);
        TweaksState cur = readState(shell);
        if (!cur.blockDevicePath.isEmpty()) {
            setReadAheadKb(shell, cur.blockDevicePath, preset.readAheadKb);
            if (cur.availableIoSchedulers.contains(preset.preferredIoScheduler)) {
                setIoScheduler(shell, cur.blockDevicePath, preset.preferredIoScheduler);
            }
        }
        if (cur.hasFpsgo) {
            setFpsgoEnabled(shell, preset.fpsgoEnable);
        }

        // 5. Optional RAM cleanup
        if (preset.clearRam) {
            ThermalStressEngine.RamCleanResult ram = ThermalStressEngine.clearRam(shell);
            if (ram.freedMb > 0) {
                notes.add("RAM +" + ram.freedMb + " МБ");
            }
        }

        // 6. Optional Bypass Charging
        if (preset.enableBypassIfPlugged) {
            ThermalStressEngine.BypassResult bp = ThermalStressEngine.setManualBypassCharging(shell, true, battery);
            notes.add(bp.active ? "Bypass ВКЛ" : bp.message);
        }

        String summary = preset.name + ": " + String.join(" · ", notes);
        return new PresetApplyResult(true, summary, tRes.success ? tRes.profile : ThermalControlEngine.ThermalProfile.STOCK);
    }
}
