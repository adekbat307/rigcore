package io.github.adekbat307.rigcore.hardware;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.view.Display;

import io.github.adekbat307.rigcore.core.CommandSanitizer;
import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.List;

public final class TelemetryReader {

    private static final String DISCOVER_THERMAL_CMD =
            "for z in /sys/class/thermal/thermal_zone*; do "
            + "[ -r \"$z/type\" ] || continue; "
            + "t=$(cat \"$z/type\" 2>/dev/null); "
            + "case \"$t\" in *cpu-big*|*cpu-medium*|*soc-top*|*skin*|*cpu_big*) echo \"$z=$t\" ;; esac; "
            + "done | head -n 8";

    private final Context appContext;
    private final ShellExecutor shell;

    private volatile String prevProcStat = "";
    private volatile String cachedThermalReadCmd;
    private volatile boolean thermalDiscovered = false;
    private volatile long lastThermalAttemptMs = 0L;

    public TelemetryReader(Context ctx, ShellExecutor shell) {
        this.appContext = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        this.shell = shell;
    }

    public HardwareModels.TelemetrySnapshot readSnapshot() {
        long now = System.currentTimeMillis();
        int refreshHz = readDisplayRefreshHz();
        if (!shell.isRootAvailable()) {
            return readSdkFallback(now, refreshHz);
        }
        ensureThermalCache();
        String batchCmd = buildBatchCommand();
        ShellExecutor.ExecResult res = shell.exec(batchCmd, 2500L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return readSdkFallback(now, refreshHz);
        }
        HardwareModels.TelemetrySnapshot snap = TelemetryParser.parseBatchedTick(
                res.stdout, prevProcStat, refreshHz, now
        );
        if (!snap.rawProcStat.isEmpty()) {
            prevProcStat = snap.rawProcStat;
        }
        if (!snap.rootBacked) {
            return readSdkFallback(now, refreshHz);
        }
        return snap;
    }

    private void ensureThermalCache() {
        if (thermalDiscovered) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastThermalAttemptMs < 10_000L) {
            return;
        }
        lastThermalAttemptMs = now;
        ShellExecutor.ExecResult res = shell.exec(DISCOVER_THERMAL_CMD, 2000L);
        if (!res.isSuccess()) {
            return;
        }
        thermalDiscovered = true;
        if (res.stdout.isEmpty()) {
            cachedThermalReadCmd = "";
            return;
        }
        List<String> snippets = new ArrayList<>();
        for (String line : res.stdout.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String zoneDir = line.substring(0, eq).trim();
            String type = line.substring(eq + 1).trim().replaceAll("[^A-Za-z0-9_.-]", "");
            String tempPath = zoneDir + "/temp";
            if (CommandSanitizer.isValidSysfsPath(tempPath) && !type.isEmpty()) {
                snippets.add("echo \"" + type + "=$(cat " + tempPath + " 2>/dev/null)\"");
            }
        }
        cachedThermalReadCmd = String.join("; ", snippets);
    }

    private String buildBatchCommand() {
        String thm = (cachedThermalReadCmd != null && !cachedThermalReadCmd.isEmpty())
                ? cachedThermalReadCmd
                : "true";
        return "echo '===STAT==='; head -n 1 /proc/stat 2>/dev/null; "
                + "echo '===CPU==='; cat /sys/devices/system/cpu/cpufreq/policy*/scaling_cur_freq 2>/dev/null; "
                + "echo '===GPU==='; if [ -r /proc/gpufreqv2/gpufreq_status ]; then grep -m1 'Index:' /proc/gpufreqv2/gpufreq_status 2>/dev/null; else cat /sys/class/devfreq/*mali*/cur_freq /sys/class/devfreq/*kgsl*/cur_freq 2>/dev/null | head -n 1; fi; "
                + "echo '===GPUUTIL==='; cat /sys/kernel/ged/hal/gpu_utilization 2>/dev/null; "
                + "echo '===FPS==='; cat /sys/kernel/fpsgo/fstb/fpsgo_status 2>/dev/null; "
                + "echo '===BAT==='; "
                + "plg=0; for p in /sys/class/power_supply/usb/online /sys/class/power_supply/ac/online /sys/class/power_supply/wireless/online; do [ \"$(cat \"$p\" 2>/dev/null)\" = '1' ] && plg=1; done; "
                + "printf '%s|%s|%s|%s|%s|%s\\n' "
                + "\"$(cat /sys/class/power_supply/battery/status 2>/dev/null)\" "
                + "\"$(cat /sys/class/power_supply/battery/capacity 2>/dev/null)\" "
                + "\"$(cat /sys/class/power_supply/battery/temp 2>/dev/null)\" "
                + "\"$(cat /sys/class/power_supply/battery/voltage_now 2>/dev/null)\" "
                + "\"$(cat /sys/class/power_supply/battery/current_now 2>/dev/null)\" "
                + "\"$plg\"; "
                + "echo '===THM==='; " + thm + "; "
                + "echo '===MEM==='; head -n 4 /proc/meminfo 2>/dev/null";
    }

    private HardwareModels.TelemetrySnapshot readSdkFallback(long now, int refreshHz) {
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryIntent = appContext.registerReceiver(null, filter);
        int level = 0;
        boolean charging = false;
        boolean pluggedIn = false;
        float tempC = 0f;
        float voltageV = 0f;
        if (batteryIntent != null) {
            int rawLevel = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) {
                level = Math.round(rawLevel * 100f / scale);
            }
            int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            pluggedIn = charging || batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            int rawTemp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            tempC = rawTemp / 10.0f;
            int rawVoltMv = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            voltageV = rawVoltMv / 1000.0f;
        }
        int currentMa = 0;
        float watts = 0f;
        BatteryManager bm = (BatteryManager) appContext.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            long ua = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (ua != Long.MIN_VALUE && ua != 0L) {
                double ampsAbs = Math.abs(ua) / 1_000_000.0;
                currentMa = (int) Math.round(ampsAbs * 1000.0 * (charging ? 1.0 : -1.0));
                watts = (float) (voltageV * ampsAbs * (charging ? 1.0 : -1.0));
            }
        }

        long totalMb = 0L;
        long availMb = 0L;
        ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            totalMb = mi.totalMem / (1024L * 1024L);
            availMb = mi.availMem / (1024L * 1024L);
        }

        return new HardwareModels.TelemetrySnapshot(
                now,
                false,
                new HardwareModels.FpsReading(0, refreshHz, "", "SDK"),
                new HardwareModels.BatteryThermalStatus(level, charging, pluggedIn, tempC, watts, currentMa, voltageV, 0f, 0f),
                0,
                0,
                0,
                0,
                refreshHz,
                totalMb,
                availMb,
                ""
        );
    }

    private int readDisplayRefreshHz() {
        DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            Display display = dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (display != null) {
                return Math.round(display.getRefreshRate());
            }
        }
        return 60;
    }
}
