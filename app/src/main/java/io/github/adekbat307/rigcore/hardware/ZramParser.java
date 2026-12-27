package io.github.adekbat307.rigcore.hardware;

import java.util.ArrayList;
import java.util.List;

public final class ZramParser {

    public static final long OOM_SAFETY_HEADROOM_MB = 512L;

    private ZramParser() {
    }

    public static HardwareModels.ZramStatus parseZramStatus(
            String disksizeRaw,
            String compAlgoRaw,
            String mmStatRaw,
            String swappinessRaw,
            String meminfoRaw) {
        long diskBytes = CpuParser.parseLongSafe(disksizeRaw != null ? disksizeRaw.trim() : "", -1L);
        String activeAlgo = "";
        List<String> algos = new ArrayList<>();
        if (compAlgoRaw != null && !compAlgoRaw.trim().isEmpty()) {
            for (String tok : compAlgoRaw.trim().split("\\s+")) {
                if (tok.startsWith("[") && tok.endsWith("]") && tok.length() > 2) {
                    String clean = tok.substring(1, tok.length() - 1);
                    activeAlgo = clean;
                    algos.add(clean);
                } else if (!tok.isEmpty()) {
                    algos.add(tok);
                }
            }
        }

        long origBytes = 0L;
        long comprBytes = 0L;
        long memUsedBytes = 0L;
        if (mmStatRaw != null && !mmStatRaw.trim().isEmpty()) {
            String[] parts = mmStatRaw.trim().split("\\s+");
            if (parts.length >= 3) {
                origBytes = CpuParser.parseLongSafe(parts[0], 0L);
                comprBytes = CpuParser.parseLongSafe(parts[1], 0L);
                memUsedBytes = CpuParser.parseLongSafe(parts[2], 0L);
            }
        }

        double ratio = 0.0;
        if (origBytes > 0L && comprBytes > 0L) {
            double r = (double) origBytes / (double) comprBytes;
            if (!Double.isNaN(r) && !Double.isInfinite(r)) {
                ratio = r;
            }
        }

        int swappiness = CpuParser.parseIntSafe(swappinessRaw != null ? swappinessRaw.trim() : "", 60);
        long memTotalKb = parseMeminfoKb(meminfoRaw, "MemTotal:");
        long memAvailKb = parseMeminfoKb(meminfoRaw, "MemAvailable:");

        boolean available = diskBytes >= 0L && !algos.isEmpty();
        if (!available) {
            return HardwareModels.ZramStatus.unavailable();
        }
        return new HardwareModels.ZramStatus(
                true,
                diskBytes,
                activeAlgo,
                algos,
                origBytes,
                comprBytes,
                memUsedBytes,
                ratio,
                swappiness,
                memTotalKb / 1024L,
                memAvailKb / 1024L
        );
    }

    public static HardwareModels.ZramSafetyResult validateResizeSafety(
            HardwareModels.ZramStatus status,
            long targetBytes) {
        if (status == null || !status.available) {
            return new HardwareModels.ZramSafetyResult(false, 0L, "ZRAM недоступен");
        }
        if (targetBytes < 0L) {
            return new HardwareModels.ZramSafetyResult(false, 0L, "Некорректный размер ZRAM");
        }
        long requiredMb = status.origDataMb + OOM_SAFETY_HEADROOM_MB;
        if (status.origDataBytes > 0L && status.memAvailableMb < requiredMb) {
            long missingMb = requiredMb - status.memAvailableMb;
            return new HardwareModels.ZramSafetyResult(
                    false,
                    missingMb,
                    "Недостаточно свободной ОЗУ для безопасного swapoff: не хватает " + missingMb + " МБ (нужно " + requiredMb + " МБ)"
            );
        }
        return new HardwareModels.ZramSafetyResult(true, 0L, "");
    }

    static long parseMeminfoKb(String meminfo, String prefix) {
        if (meminfo == null || meminfo.isEmpty()) {
            return 0L;
        }
        for (String line : meminfo.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(prefix)) {
                String rest = trimmed.substring(prefix.length()).trim();
                String[] parts = rest.split("\\s+");
                if (parts.length > 0) {
                    return CpuParser.parseLongSafe(parts[0], 0L);
                }
            }
        }
        return 0L;
    }
}
