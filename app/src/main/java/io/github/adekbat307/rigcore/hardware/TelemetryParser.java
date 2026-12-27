package io.github.adekbat307.rigcore.hardware;

import java.util.Locale;

public final class TelemetryParser {

    private TelemetryParser() {
    }

    public static HardwareModels.FpsReading parseFpsgoStatus(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return new HardwareModels.FpsReading(0, 0, "", "NONE");
        }
        int bestAppFps = 0;
        int bestAppTarget = 0;
        String bestAppName = "";

        int fallbackFps = 0;
        int fallbackTarget = 0;
        String fallbackName = "";

        for (String line : raw.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("tid") || trimmed.startsWith("dfps_ceiling")) {
                continue;
            }
            String[] cols = trimmed.split("\\s+");
            if (cols.length < 5) {
                continue;
            }
            String name = cols[2];
            int curFps = CpuParser.parseIntSafe(cols[3], 0);
            int targetFps = CpuParser.parseIntSafe(cols[4], 0);
            if (curFps <= 0 || curFps > 360) {
                continue;
            }
            String lower = name.toLowerCase(Locale.US);
            if (lower.contains("systemui") || lower.contains("rigcore")) {
                continue;
            }
            if ("adpf".equals(lower)) {
                if (curFps > fallbackFps) {
                    fallbackFps = curFps;
                    fallbackTarget = targetFps > 1 ? targetFps : curFps;
                    fallbackName = name;
                }
                continue;
            }
            if (curFps > bestAppFps) {
                bestAppFps = curFps;
                bestAppTarget = targetFps;
                bestAppName = name;
            }
        }

        if (bestAppFps > 0) {
            return new HardwareModels.FpsReading(bestAppFps, bestAppTarget, bestAppName, "FPSGO");
        }
        if (fallbackFps > 0) {
            return new HardwareModels.FpsReading(fallbackFps, fallbackTarget, fallbackName, "FPSGO");
        }
        return new HardwareModels.FpsReading(0, 0, "", "NONE");
    }

    public static HardwareModels.BatteryThermalStatus parseBatteryAndPower(
            String statusRaw,
            String capRaw,
            String tempRaw,
            String voltUvRaw,
            String currUaRaw,
            float cpuPeakTempC,
            float socTempC) {
        return parseBatteryAndPower(statusRaw, capRaw, tempRaw, voltUvRaw, currUaRaw, "", cpuPeakTempC, socTempC);
    }

    public static HardwareModels.BatteryThermalStatus parseBatteryAndPower(
            String statusRaw,
            String capRaw,
            String tempRaw,
            String voltUvRaw,
            String currUaRaw,
            String pluggedRaw,
            float cpuPeakTempC,
            float socTempC) {
        String st = statusRaw != null ? statusRaw.trim() : "";
        boolean charging = "Charging".equalsIgnoreCase(st) || "Full".equalsIgnoreCase(st);
        boolean pluggedIn = charging || "1".equals(pluggedRaw != null ? pluggedRaw.trim() : "");
        int cap = Math.max(0, Math.min(100, CpuParser.parseIntSafe(capRaw, 0)));
        int tempDeci = CpuParser.parseIntSafe(tempRaw, 0);
        float batteryTempC = tempDeci > 1000 ? (tempDeci / 1000.0f) : (tempDeci / 10.0f);
        if (batteryTempC < -20f || batteryTempC > 120f) {
            batteryTempC = 0f;
        }
        long voltUv = CpuParser.parseLongSafe(voltUvRaw, 0L);
        long currUa = CpuParser.parseLongSafe(currUaRaw, 0L);

        // Linux power_supply/battery reports voltage_now in uV (or mV if <100k) and current_now in uA
        double volts = voltUv > 100_000L ? (voltUv / 1_000_000.0) : (voltUv / 1000.0);
        double ampsAbs = Math.abs(currUa) / 1_000_000.0;
        float signedWatts = (float) (volts * ampsAbs * (charging ? 1.0 : -1.0));
        int currentMa = (int) Math.round(ampsAbs * 1000.0 * (charging ? 1.0 : -1.0));

        return new HardwareModels.BatteryThermalStatus(
                cap,
                charging,
                pluggedIn,
                batteryTempC,
                signedWatts,
                currentMa,
                (float) volts,
                cpuPeakTempC,
                socTempC
        );
    }

    public static HardwareModels.ThermalPick parseThermalZones(String rawZones) {
        if (rawZones == null || rawZones.trim().isEmpty()) {
            return new HardwareModels.ThermalPick(0f, 0f);
        }
        float cpuPeak = 0f;
        float socTemp = 0f;
        for (String line : rawZones.split("\n")) {
            String trimmed = line.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String type = trimmed.substring(0, eq).trim().toLowerCase(Locale.US);
            long rawVal = CpuParser.parseLongSafe(trimmed.substring(eq + 1).trim(), Long.MIN_VALUE);
            if (rawVal == Long.MIN_VALUE) {
                continue;
            }
            float tempC = Math.abs(rawVal) > 1000L ? (rawVal / 1000.0f) : (float) rawVal;
            if (tempC < -20f || tempC > 130f) {
                continue;
            }
            if (type.contains("cpu") || type.contains("big") || type.contains("core")) {
                if (tempC > cpuPeak) {
                    cpuPeak = tempC;
                }
            } else if (type.contains("soc") || type.contains("skin") || type.contains("ap")) {
                if (tempC > socTemp) {
                    socTemp = tempC;
                }
            }
        }
        if (socTemp == 0f && cpuPeak > 0f) {
            socTemp = cpuPeak;
        }
        return new HardwareModels.ThermalPick(cpuPeak, socTemp);
    }

    public static HardwareModels.TelemetrySnapshot parseBatchedTick(
            String rawBatch,
            String prevProcStat,
            int displayRefreshHz,
            long nowMs) {
        if (rawBatch == null || rawBatch.trim().isEmpty() || !rawBatch.contains("===STAT===")) {
            return new HardwareModels.TelemetrySnapshot(
                    nowMs,
                    false,
                    new HardwareModels.FpsReading(0, displayRefreshHz, "", "NONE"),
                    new HardwareModels.BatteryThermalStatus(0, false, 0f, 0f, 0, 0f, 0f, 0f),
                    0,
                    0,
                    0,
                    0,
                    displayRefreshHz,
                    0L,
                    0L,
                    ""
            );
        }

        String statSec = GpuRepository.extractSection(rawBatch, "===STAT===", "===CPU===");
        String cpuSec = GpuRepository.extractSection(rawBatch, "===CPU===", "===GPU===");
        String gpuSec = GpuRepository.extractSection(rawBatch, "===GPU===", "===GPUUTIL===");
        String gpuUtilSec = GpuRepository.extractSection(rawBatch, "===GPUUTIL===", "===FPS===");
        String fpsSec = GpuRepository.extractSection(rawBatch, "===FPS===", "===BAT===");
        String batSec = GpuRepository.extractSection(rawBatch, "===BAT===", "===THM===");
        String thmSec = GpuRepository.extractSection(rawBatch, "===THM===", "===MEM===");
        String memSec = GpuRepository.extractSection(rawBatch, "===MEM===", null);

        int cpuLoad = CpuParser.parseCpuStatDelta(prevProcStat, statSec);
        int cpuPeakMhz = 0;
        for (String line : cpuSec.split("\n")) {
            long khz = CpuParser.parseLongSafe(line.trim(), 0L);
            int mhz = (int) Math.round(khz / 1000.0);
            if (mhz > cpuPeakMhz) {
                cpuPeakMhz = mhz;
            }
        }

        HardwareModels.GpuStatus gpuStatus = GpuParser.parseGpufreqStatus(gpuSec, gpuUtilSec, "0", "-1", "-1");
        int gpuFreqMhz = gpuStatus.available ? gpuStatus.currentFreqMhz : parseDevfreqMhzFallback(gpuSec);
        int gpuLoadPct = gpuStatus.available ? gpuStatus.utilizationPct : GpuParser.parseFirstInt(gpuUtilSec, 0);

        HardwareModels.FpsReading fps = parseFpsgoStatus(fpsSec);
        HardwareModels.ThermalPick thermal = parseThermalZones(thmSec);

        String[] batParts = batSec.split("\\|", -1);
        String bStatus = batParts.length > 0 ? batParts[0] : "";
        String bCap = batParts.length > 1 ? batParts[1] : "";
        String bTemp = batParts.length > 2 ? batParts[2] : "";
        String bVolt = batParts.length > 3 ? batParts[3] : "";
        String bCurr = batParts.length > 4 ? batParts[4] : "";
        String bPlugged = batParts.length > 5 ? batParts[5] : "";
        HardwareModels.BatteryThermalStatus bat = parseBatteryAndPower(
                bStatus, bCap, bTemp, bVolt, bCurr, bPlugged, thermal.cpuPeakC, thermal.socTempC
        );

        long memTotalMb = ZramParser.parseMeminfoKb(memSec, "MemTotal:") / 1024L;
        long memAvailMb = ZramParser.parseMeminfoKb(memSec, "MemAvailable:") / 1024L;

        return new HardwareModels.TelemetrySnapshot(
                nowMs,
                true,
                fps,
                bat,
                cpuLoad,
                cpuPeakMhz,
                gpuFreqMhz,
                Math.max(0, Math.min(100, gpuLoadPct)),
                displayRefreshHz,
                memTotalMb,
                memAvailMb,
                statSec
        );
    }

    private static int parseDevfreqMhzFallback(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0;
        }
        long val = CpuParser.parseLongSafe(raw.trim().split("\\s+")[0], 0L);
        if (val > 10_000_000L) {
            return (int) Math.round(val / 1_000_000.0);
        }
        if (val > 10_000L) {
            return (int) Math.round(val / 1000.0);
        }
        return (int) val;
    }
}
