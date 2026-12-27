package io.github.adekbat307.rigcore.hardware;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CpuParser {

    public static final String PRESET_ECONOMY = "ECONOMY";
    public static final String PRESET_BALANCE = "BALANCE";
    public static final String PRESET_MAX = "MAX";

    private CpuParser() {
    }

    public static List<HardwareModels.CpuCluster> parsePolicies(String rawBatch) {
        List<HardwareModels.CpuCluster> result = new ArrayList<>();
        if (rawBatch == null || rawBatch.trim().isEmpty()) {
            return result;
        }
        String[] blocks = rawBatch.split("===POLICY ");
        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int headerEnd = trimmed.indexOf("===");
            if (headerEnd <= 0) {
                continue;
            }
            int policyId = parseIntSafe(trimmed.substring(0, headerEnd).trim(), -1);
            if (policyId < 0) {
                continue;
            }
            String body = trimmed.substring(headerEnd + 3);
            String related = "";
            long cpuinfoMin = 0L;
            long cpuinfoMax = 0L;
            long scalingCur = 0L;
            long scalingMin = 0L;
            long scalingMax = 0L;
            String gov = "";
            List<String> availGovs = new ArrayList<>();
            List<Long> availFreqs = new ArrayList<>();

            for (String line : body.split("\n")) {
                String l = line.trim();
                int eq = l.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = l.substring(0, eq).trim();
                String val = l.substring(eq + 1).trim();
                switch (key) {
                    case "related_cpus":
                        related = val;
                        break;
                    case "cpuinfo_min":
                        cpuinfoMin = parseLongSafe(val, 0L);
                        break;
                    case "cpuinfo_max":
                        cpuinfoMax = parseLongSafe(val, 0L);
                        break;
                    case "scaling_cur":
                        scalingCur = parseLongSafe(val, 0L);
                        break;
                    case "scaling_min":
                        scalingMin = parseLongSafe(val, 0L);
                        break;
                    case "scaling_max":
                        scalingMax = parseLongSafe(val, 0L);
                        break;
                    case "governor":
                        gov = val;
                        break;
                    case "avail_gov":
                        for (String g : val.split("\\s+")) {
                            if (!g.isEmpty()) {
                                availGovs.add(g);
                            }
                        }
                        break;
                    case "avail_freq":
                        for (String f : val.split("\\s+")) {
                            long khz = parseLongSafe(f, -1L);
                            if (khz > 0L && !availFreqs.contains(khz)) {
                                availFreqs.add(khz);
                            }
                        }
                        break;
                    default:
                        break;
                }
            }

            Collections.sort(availFreqs);
            if (cpuinfoMin <= 0L && !availFreqs.isEmpty()) {
                cpuinfoMin = availFreqs.get(0);
            }
            if (cpuinfoMax <= 0L && !availFreqs.isEmpty()) {
                cpuinfoMax = availFreqs.get(availFreqs.size() - 1);
            }
            if (scalingMin <= 0L) {
                scalingMin = cpuinfoMin;
            }
            if (scalingMax <= 0L) {
                scalingMax = cpuinfoMax;
            }
            result.add(new HardwareModels.CpuCluster(
                    policyId,
                    related,
                    cpuinfoMin,
                    cpuinfoMax,
                    scalingMin,
                    scalingMax,
                    scalingCur,
                    gov,
                    availGovs,
                    availFreqs
            ));
        }
        result.sort(Comparator.comparingInt(c -> c.policyId));
        return result;
    }

    public static Map<Integer, HardwareModels.CpuTarget> computeProfileTargets(
            List<HardwareModels.CpuCluster> clusters,
            String preset) {
        Map<Integer, HardwareModels.CpuTarget> out = new LinkedHashMap<>();
        if (clusters == null || clusters.isEmpty()) {
            return out;
        }
        String mode = preset != null ? preset.toUpperCase() : PRESET_BALANCE;
        for (int i = 0; i < clusters.size(); i++) {
            HardwareModels.CpuCluster c = clusters.get(i);
            boolean isLittle = (i == 0);
            long minHw = c.cpuinfoMinKhz > 0L ? c.cpuinfoMinKhz : c.scalingMinKhz;
            long maxHw = c.cpuinfoMaxKhz > 0L ? c.cpuinfoMaxKhz : c.scalingMaxKhz;

            if (PRESET_ECONOMY.equals(mode)) {
                double ratio = isLittle ? 0.75 : 0.62;
                long desiredMax = Math.round(maxHw * ratio);
                long snappedMax = snapToNearest(c.availableFreqsKhz, desiredMax, minHw, maxHw);
                String gov = pickGovernor(c.availableGovernors, "schedutil", "sugov_ext", "conservative", "powersave", c.governor);
                out.put(c.policyId, new HardwareModels.CpuTarget(c.policyId, gov, minHw, snappedMax));
            } else if (PRESET_MAX.equals(mode)) {
                long desiredMin = Math.round(maxHw * 0.50);
                long snappedMin = snapToNearest(c.availableFreqsKhz, desiredMin, minHw, maxHw);
                String gov = pickGovernor(c.availableGovernors, "performance", "schedutil", "sugov_ext", c.governor);
                out.put(c.policyId, new HardwareModels.CpuTarget(c.policyId, gov, snappedMin, maxHw));
            } else {
                String gov = pickGovernor(c.availableGovernors, "sugov_ext", "schedutil", c.governor);
                out.put(c.policyId, new HardwareModels.CpuTarget(c.policyId, gov, minHw, maxHw));
            }
        }
        return out;
    }

    public static int parseCpuStatDelta(String prevStat, String currStat) {
        long[] p = parseAggregateCpuLine(prevStat);
        long[] c = parseAggregateCpuLine(currStat);
        if (p == null || c == null) {
            return 0;
        }
        long totalDelta = c[0] - p[0];
        long idleDelta = c[1] - p[1];
        if (totalDelta <= 0L) {
            return 0;
        }
        long busy = Math.max(0L, totalDelta - idleDelta);
        int pct = (int) Math.round((busy * 100.0) / totalDelta);
        return Math.max(0, Math.min(100, pct));
    }

    private static long[] parseAggregateCpuLine(String stat) {
        if (stat == null || stat.isEmpty()) {
            return null;
        }
        for (String line : stat.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("cpu ")) {
                String[] parts = trimmed.split("\\s+");
                if (parts.length < 5) {
                    return null;
                }
                long total = 0L;
                for (int i = 1; i < parts.length; i++) {
                    long val = parseLongSafe(parts[i], -1L);
                    if (val < 0L) {
                        return null;
                    }
                    total += val;
                }
                long idle = parseLongSafe(parts[4], 0L)
                        + (parts.length > 5 ? parseLongSafe(parts[5], 0L) : 0L);
                return new long[]{total, idle};
            }
        }
        return null;
    }

    private static long snapToNearest(List<Long> freqs, long target, long minFallback, long maxFallback) {
        if (freqs == null || freqs.isEmpty()) {
            return Math.max(minFallback, Math.min(maxFallback, target));
        }
        long best = freqs.get(0);
        long bestDist = Math.abs(best - target);
        for (Long f : freqs) {
            long dist = Math.abs(f - target);
            if (dist < bestDist) {
                bestDist = dist;
                best = f;
            }
        }
        return best;
    }

    private static String pickGovernor(List<String> avail, String... preferred) {
        if (avail != null && !avail.isEmpty()) {
            for (String p : preferred) {
                if (p != null && avail.contains(p)) {
                    return p;
                }
            }
            return avail.get(0);
        }
        for (String p : preferred) {
            if (p != null && !p.isEmpty()) {
                return p;
            }
        }
        return "schedutil";
    }

    static int parseIntSafe(String s, int fallback) {
        if (s == null || s.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static long parseLongSafe(String s, long fallback) {
        if (s == null || s.isEmpty()) {
            return fallback;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
