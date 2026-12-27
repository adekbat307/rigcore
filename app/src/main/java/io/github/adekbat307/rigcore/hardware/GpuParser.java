package io.github.adekbat307.rigcore.hardware;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GpuParser {

    private static final Pattern GPU_OPP_STATUS_PATTERN = Pattern.compile(
            "Index:\\s*(-?\\d+),\\s*Freq:\\s*(\\d+),\\s*Volt:\\s*(\\d+)");

    private static final Pattern OPP_TABLE_ROW_PATTERN = Pattern.compile(
            "\\[(\\d+)]\\s*freq:\\s*(\\d+),\\s*volt:\\s*(\\d+).*?power:\\s*(\\d+)");

    private GpuParser() {
    }

    public static HardwareModels.GpuStatus parseGpufreqStatus(
            String statusRaw,
            String utilRaw,
            String upboundRaw,
            String boostRaw,
            String fixedOppRaw) {
        if (statusRaw == null || statusRaw.trim().isEmpty()) {
            return HardwareModels.GpuStatus.unavailable();
        }
        Matcher m = GPU_OPP_STATUS_PATTERN.matcher(statusRaw);
        if (!m.find()) {
            return HardwareModels.GpuStatus.unavailable();
        }
        int oppIdx = CpuParser.parseIntSafe(m.group(1), -1);
        long freqKhz = CpuParser.parseLongSafe(m.group(2), 0L);
        int freqMhz = (int) Math.round(freqKhz / 1000.0);
        int voltRaw = CpuParser.parseIntSafe(m.group(3), 0);
        // MTK gpufreqv2 reports voltage in 10uV units (e.g., 48125 -> 481 mV, 81875 -> 818 mV)
        int voltageMv = voltRaw > 10000 ? (voltRaw / 100) : voltRaw;
        int util = clampPct(parseFirstInt(utilRaw, 0));
        int upbound = parseFirstInt(upboundRaw, 0);
        int boost = parseFirstInt(boostRaw, -1);
        int fixed = parseFirstInt(fixedOppRaw, -1);

        return new HardwareModels.GpuStatus(
                true,
                HardwareModels.GpuBackend.MTK_GPUFREQ_V2,
                "/proc/gpufreqv2",
                oppIdx,
                freqMhz,
                0,
                0,
                voltageMv,
                util,
                upbound,
                boost,
                fixed,
                "gpufreqv2",
                Collections.emptyList()
        );
    }

    public static List<HardwareModels.GpuOppEntry> parseOppTable(String raw) {
        List<HardwareModels.GpuOppEntry> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return out;
        }
        for (String line : raw.split("\n")) {
            Matcher m = OPP_TABLE_ROW_PATTERN.matcher(line);
            if (!m.find()) {
                continue;
            }
            int idx = CpuParser.parseIntSafe(m.group(1), -1);
            long freqKhz = CpuParser.parseLongSafe(m.group(2), 0L);
            int voltRaw = CpuParser.parseIntSafe(m.group(3), 0);
            int power = CpuParser.parseIntSafe(m.group(4), 0);
            if (idx >= 0 && freqKhz > 0L) {
                int freqMhz = (int) Math.round(freqKhz / 1000.0);
                int voltMv = voltRaw > 10000 ? (voltRaw / 100) : voltRaw;
                out.add(new HardwareModels.GpuOppEntry(idx, freqMhz, voltMv, power));
            }
        }
        return out;
    }

    public static HardwareModels.GpuStatus parseDevfreq(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return HardwareModels.GpuStatus.unavailable();
        }
        String path = "";
        long curHz = 0L;
        long minHz = 0L;
        long maxHz = 0L;
        String gov = "";
        List<Long> avail = new ArrayList<>();
        for (String line : raw.split("\n")) {
            String l = line.trim();
            int eq = l.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String k = l.substring(0, eq).trim();
            String v = l.substring(eq + 1).trim();
            switch (k) {
                case "path":
                    path = v;
                    break;
                case "cur_freq":
                    curHz = CpuParser.parseLongSafe(v, 0L);
                    break;
                case "min_freq":
                    minHz = CpuParser.parseLongSafe(v, 0L);
                    break;
                case "max_freq":
                    maxHz = CpuParser.parseLongSafe(v, 0L);
                    break;
                case "governor":
                    gov = v;
                    break;
                case "avail":
                    for (String tok : v.split("\\s+")) {
                        long hz = CpuParser.parseLongSafe(tok, -1L);
                        if (hz > 0L && !avail.contains(hz)) {
                            avail.add(hz);
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        if (path.isEmpty() && curHz <= 0L && maxHz <= 0L) {
            return HardwareModels.GpuStatus.unavailable();
        }
        Collections.sort(avail);
        return new HardwareModels.GpuStatus(
                true,
                HardwareModels.GpuBackend.DEVFREQ,
                path,
                -1,
                hzToMhz(curHz),
                hzToMhz(minHz),
                hzToMhz(maxHz),
                0,
                0,
                0,
                -1,
                -1,
                gov,
                avail
        );
    }

    private static int hzToMhz(long hz) {
        if (hz <= 0L) {
            return 0;
        }
        if (hz > 10_000_000L) {
            return (int) Math.round(hz / 1_000_000.0);
        }
        if (hz > 10_000L) {
            return (int) Math.round(hz / 1000.0);
        }
        return (int) hz;
    }

    static int parseFirstInt(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        String[] toks = raw.trim().split("\\s+");
        return CpuParser.parseIntSafe(toks[0], fallback);
    }

    private static int clampPct(int v) {
        return Math.max(0, Math.min(100, v));
    }
}
