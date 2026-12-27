package io.github.adekbat307.rigcore.hardware;

import java.util.Collections;
import java.util.List;

public final class HardwareModels {

    private HardwareModels() {
    }

    public static final class CpuCluster {
        public final int policyId;
        public final String relatedCpus;
        public final long cpuinfoMinKhz;
        public final long cpuinfoMaxKhz;
        public final long scalingMinKhz;
        public final long scalingMaxKhz;
        public final long curFreqKhz;
        public final String governor;
        public final List<String> availableGovernors;
        public final List<Long> availableFreqsKhz;

        public CpuCluster(
                int policyId,
                String relatedCpus,
                long cpuinfoMinKhz,
                long cpuinfoMaxKhz,
                long scalingMinKhz,
                long scalingMaxKhz,
                long curFreqKhz,
                String governor,
                List<String> availableGovernors,
                List<Long> availableFreqsKhz) {
            this.policyId = policyId;
            this.relatedCpus = relatedCpus != null ? relatedCpus : "";
            this.cpuinfoMinKhz = cpuinfoMinKhz;
            this.cpuinfoMaxKhz = cpuinfoMaxKhz;
            this.scalingMinKhz = scalingMinKhz;
            this.scalingMaxKhz = scalingMaxKhz;
            this.curFreqKhz = curFreqKhz;
            this.governor = governor != null ? governor : "";
            this.availableGovernors = availableGovernors != null
                    ? Collections.unmodifiableList(availableGovernors)
                    : Collections.emptyList();
            this.availableFreqsKhz = availableFreqsKhz != null
                    ? Collections.unmodifiableList(availableFreqsKhz)
                    : Collections.emptyList();
        }

        public String displayLabel() {
            if (policyId == 0) {
                return "Little (" + relatedCpus.replace(' ', ',') + ")";
            }
            if (cpuinfoMaxKhz >= 3000000L && !relatedCpus.contains(" ")) {
                return "Big (" + relatedCpus + ")";
            }
            return "Cluster " + policyId + " (" + relatedCpus.replace(' ', ',') + ")";
        }
    }

    public static final class CpuTarget {
        public final int policyId;
        public final String governor;
        public final long minKhz;
        public final long maxKhz;

        public CpuTarget(int policyId, String governor, long minKhz, long maxKhz) {
            this.policyId = policyId;
            this.governor = governor;
            this.minKhz = minKhz;
            this.maxKhz = maxKhz;
        }
    }

    public enum GpuBackend {
        NONE,
        MTK_GPUFREQ_V2,
        DEVFREQ
    }

    public static final class GpuOppEntry {
        public final int index;
        public final int freqMhz;
        public final int voltageMv;
        public final int powerMw;

        public GpuOppEntry(int index, int freqMhz, int voltageMv, int powerMw) {
            this.index = index;
            this.freqMhz = freqMhz;
            this.voltageMv = voltageMv;
            this.powerMw = powerMw;
        }
    }

    public static final class GpuStatus {
        public final boolean available;
        public final GpuBackend backend;
        public final String devfreqPath;
        public final int currentOppIndex;
        public final int currentFreqMhz;
        public final int minFreqMhz;
        public final int maxFreqMhz;
        public final int voltageMv;
        public final int utilizationPct;
        public final int upboundOpp;
        public final int boostOpp;
        public final int fixedOpp;
        public final String governor;
        public final List<Long> devfreqAvailHz;

        public GpuStatus(
                boolean available,
                GpuBackend backend,
                String devfreqPath,
                int currentOppIndex,
                int currentFreqMhz,
                int minFreqMhz,
                int maxFreqMhz,
                int voltageMv,
                int utilizationPct,
                int upboundOpp,
                int boostOpp,
                int fixedOpp,
                String governor,
                List<Long> devfreqAvailHz) {
            this.available = available;
            this.backend = backend != null ? backend : GpuBackend.NONE;
            this.devfreqPath = devfreqPath != null ? devfreqPath : "";
            this.currentOppIndex = currentOppIndex;
            this.currentFreqMhz = currentFreqMhz;
            this.minFreqMhz = minFreqMhz;
            this.maxFreqMhz = maxFreqMhz;
            this.voltageMv = voltageMv;
            this.utilizationPct = utilizationPct;
            this.upboundOpp = upboundOpp;
            this.boostOpp = boostOpp;
            this.fixedOpp = fixedOpp;
            this.governor = governor != null ? governor : "";
            this.devfreqAvailHz = devfreqAvailHz != null
                    ? Collections.unmodifiableList(devfreqAvailHz)
                    : Collections.emptyList();
        }

        public static GpuStatus unavailable() {
            return new GpuStatus(false, GpuBackend.NONE, "", -1, 0, 0, 0, 0, 0, 0, -1, -1, "", Collections.emptyList());
        }
    }

    public static final class ZramStatus {
        public final boolean available;
        public final long diskSizeBytes;
        public final long diskSizeMb;
        public final String activeAlgorithm;
        public final List<String> availableAlgorithms;
        public final long origDataBytes;
        public final long comprDataBytes;
        public final long memUsedBytes;
        public final long origDataMb;
        public final long comprDataMb;
        public final long memUsedMb;
        public final double compressionRatio;
        public final int swappiness;
        public final long memTotalMb;
        public final long memAvailableMb;

        public ZramStatus(
                boolean available,
                long diskSizeBytes,
                String activeAlgorithm,
                List<String> availableAlgorithms,
                long origDataBytes,
                long comprDataBytes,
                long memUsedBytes,
                double compressionRatio,
                int swappiness,
                long memTotalMb,
                long memAvailableMb) {
            this.available = available;
            this.diskSizeBytes = diskSizeBytes;
            this.diskSizeMb = diskSizeBytes / (1024L * 1024L);
            this.activeAlgorithm = activeAlgorithm != null ? activeAlgorithm : "";
            this.availableAlgorithms = availableAlgorithms != null
                    ? Collections.unmodifiableList(availableAlgorithms)
                    : Collections.emptyList();
            this.origDataBytes = origDataBytes;
            this.comprDataBytes = comprDataBytes;
            this.memUsedBytes = memUsedBytes;
            this.origDataMb = origDataBytes / (1024L * 1024L);
            this.comprDataMb = comprDataBytes / (1024L * 1024L);
            this.memUsedMb = memUsedBytes / (1024L * 1024L);
            this.compressionRatio = compressionRatio;
            this.swappiness = swappiness;
            this.memTotalMb = memTotalMb;
            this.memAvailableMb = memAvailableMb;
        }

        public static ZramStatus unavailable() {
            return new ZramStatus(false, 0L, "", Collections.emptyList(), 0L, 0L, 0L, 0.0, 60, 0L, 0L);
        }
    }

    public static final class ZramSafetyResult {
        public final boolean allowed;
        public final long missingMb;
        public final String reason;

        public ZramSafetyResult(boolean allowed, long missingMb, String reason) {
            this.allowed = allowed;
            this.missingMb = missingMb;
            this.reason = reason != null ? reason : "";
        }
    }

    public static final class ZramApplyResult {
        public final boolean success;
        public final String message;

        public ZramApplyResult(boolean success, String message) {
            this.success = success;
            this.message = message != null ? message : "";
        }
    }

    public static final class FpsReading {
        public final int fps;
        public final int targetFps;
        public final String topProcess;
        public final String source;

        public FpsReading(int fps, int targetFps, String topProcess, String source) {
            this.fps = fps;
            this.targetFps = targetFps;
            this.topProcess = topProcess != null ? topProcess : "";
            this.source = source != null ? source : "SDK";
        }
    }

    public static final class BatteryThermalStatus {
        public final int levelPct;
        public final boolean charging;
        public final boolean pluggedIn;
        public final float batteryTempC;
        public final float watts;
        public final int currentMa;
        public final float voltageV;
        public final float cpuPeakTempC;
        public final float socTempC;

        public BatteryThermalStatus(
                int levelPct,
                boolean charging,
                float batteryTempC,
                float watts,
                int currentMa,
                float voltageV,
                float cpuPeakTempC,
                float socTempC) {
            this(levelPct, charging, charging, batteryTempC, watts, currentMa, voltageV, cpuPeakTempC, socTempC);
        }

        public BatteryThermalStatus(
                int levelPct,
                boolean charging,
                boolean pluggedIn,
                float batteryTempC,
                float watts,
                int currentMa,
                float voltageV,
                float cpuPeakTempC,
                float socTempC) {
            this.levelPct = levelPct;
            this.charging = charging;
            this.pluggedIn = pluggedIn || charging;
            this.batteryTempC = batteryTempC;
            this.watts = watts;
            this.currentMa = currentMa;
            this.voltageV = voltageV;
            this.cpuPeakTempC = cpuPeakTempC;
            this.socTempC = socTempC;
        }
    }

    public static final class ThermalPick {
        public final float cpuPeakC;
        public final float socTempC;

        public ThermalPick(float cpuPeakC, float socTempC) {
            this.cpuPeakC = cpuPeakC;
            this.socTempC = socTempC;
        }
    }

    public static final class TelemetrySnapshot {
        public final long timestampMs;
        public final boolean rootBacked;
        public final FpsReading fps;
        public final BatteryThermalStatus battery;
        public final int cpuLoadPct;
        public final int cpuPeakMhz;
        public final int gpuFreqMhz;
        public final int gpuLoadPct;
        public final int refreshRateHz;
        public final long ramTotalMb;
        public final long ramAvailMb;
        public final String rawProcStat;

        public TelemetrySnapshot(
                long timestampMs,
                boolean rootBacked,
                FpsReading fps,
                BatteryThermalStatus battery,
                int cpuLoadPct,
                int cpuPeakMhz,
                int gpuFreqMhz,
                int gpuLoadPct,
                int refreshRateHz,
                long ramTotalMb,
                long ramAvailMb,
                String rawProcStat) {
            this.timestampMs = timestampMs;
            this.rootBacked = rootBacked;
            this.fps = fps != null ? fps : new FpsReading(0, 0, "", "NONE");
            this.battery = battery != null ? battery : new BatteryThermalStatus(0, false, 0f, 0f, 0, 0f, 0f, 0f);
            this.cpuLoadPct = cpuLoadPct;
            this.cpuPeakMhz = cpuPeakMhz;
            this.gpuFreqMhz = gpuFreqMhz;
            this.gpuLoadPct = gpuLoadPct;
            this.refreshRateHz = refreshRateHz;
            this.ramTotalMb = ramTotalMb;
            this.ramAvailMb = ramAvailMb;
            this.rawProcStat = rawProcStat != null ? rawProcStat : "";
        }
    }
}
